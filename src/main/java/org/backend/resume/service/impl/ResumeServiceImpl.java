package org.backend.resume.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.file.dto.response.FileResponse;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.file.repository.CommonFileRepository;
import org.backend.file.service.CommonFileService;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.dto.*;
import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.*;
import org.backend.resume.entity.*;
import org.backend.resume.enums.ResumeSectionCode;
import org.backend.resume.enums.ResumeSource;
import org.backend.resume.repository.*;
import org.backend.resume.service.ResumeService;
import org.backend.resume.service.parse.ResumeDraft;
import org.backend.resume.util.ResumeHtmlInspector;
import org.backend.resume.util.ResumePagination;
import org.backend.user.entity.User;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserService;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ResumeServiceImpl implements ResumeService {
    private static final int LIMIT = 20;
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PHONE = Pattern.compile("^[+0-9 ]+$");
    private static final ObjectMapper SNAPSHOT_MAPPER = new ObjectMapper();

    private final ResumeRepository resumeRepository;
    private final ResumeTemplateRepository templateRepository;
    private final ResumeTemplateRevisionRepository revisionRepository;
    private final CommonFileRepository fileRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final ResumeChildStore childStore;
    private final CommonFileService fileService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ResumeSummaryResponse> search(ResumeFilterRequest request) {
        ResumeFilterRequest filter = request == null ? new ResumeFilterRequest() : request;
        org.backend.common.dto.BaseFilter.validateRange(filter.getCreatedFrom(), filter.getCreatedTo(), "createdFrom/createdTo");
        String templateCode = filter.getTemplateCode() == null || filter.getTemplateCode().isBlank()
                ? null : filter.getTemplateCode().trim().toLowerCase(Locale.ROOT);
        return PageResponse.from(resumeRepository.searchOwned(
                currentUserId(), ResumePagination.keyword(filter.getKeyword()), filter.getPrimary(), templateCode,
                filter.getResumeSource(), filter.getCreatedFrom(), filter.getCreatedTo(),
                ResumePagination.pageable(filter, Sort.by(Sort.Direction.DESC, "lastModifiedAt", "id")))
                .map(ResumeSummaryResponse::from));
    }

    @Override
    @Transactional
    public ResumeDetailResponse create(CreateResumeRequest request) {
        User user = lockCurrentUser();
        requireCapacity(user.getId());
        ResumeTemplateRevision revision = selectableRevision(request.getTemplateRevisionId());
        boolean first = resumeRepository.countByUser_Id(user.getId()) == 0;
        Resume resume = resumeRepository.save(Resume.builder().user(user)
                .title(request.getTitle().trim()).primary(first).templateRevision(revision)
                .fullName(user.getFullName()).email(user.getEmail()).build());
        return detail(resume);
    }

    @Override
    @Transactional(readOnly = true)
    public void ensureCapacity() {
        requireCapacity(currentUserId());
    }

    /** The original file is the displayable CV; parsed fields only support search and matching. */
    @Override
    @Transactional
    public ResumeDetailResponse createFromDraft(String title, ResumeDraft draft, MultipartFile sourceFile) {
        User user = lockCurrentUser();
        requireCapacity(user.getId());
        CommonFile source = fileService.uploadFile(sourceFile, FileType.RESUME_SOURCE.getType());
        return saveDraft(user, title, draft, null, ResumeSource.UPLOADED, source.getId());
    }

    /** Checked before the Gemini call of the assistant so a full account or a bad template does not spend one. */
    @Override
    @Transactional(readOnly = true)
    public void ensureCanCreate(Long templateRevisionId) {
        requireCapacity(currentUserId());
        selectableRevision(templateRevisionId);
    }

    /** A resume the assistant built from what the user described in chat: same save rules, no source file. */
    @Override
    @Transactional
    public ResumeDetailResponse createFromDescription(String title, ResumeDraft draft, Long templateRevisionId) {
        User user = lockCurrentUser();
        requireCapacity(user.getId());
        return saveDraft(user, title, draft, selectableRevision(templateRevisionId), ResumeSource.BUILDER, null);
    }

    private ResumeDetailResponse saveDraft(User user, String title, ResumeDraft draft, ResumeTemplateRevision revision,
                                           ResumeSource source, Long sourceFileId) {
        ResumeProfileDto profile = draft.getProfile();
        boolean first = resumeRepository.countByUser_Id(user.getId()) == 0;
        Resume resume = resumeRepository.save(Resume.builder().user(user)
                .title(title).primary(first).templateRevision(revision).resumeSource(source)
                .sourceFileId(sourceFileId)
                .fullName(profile.getFullName() == null ? user.getFullName() : profile.getFullName())
                .headline(profile.getHeadline())
                .email(profile.getEmail() == null ? user.getEmail() : profile.getEmail())
                .phone(profile.getPhone())
                .dateOfBirth(profile.getDateOfBirth() == null ? null : LocalDate.parse(profile.getDateOfBirth()))
                .genderText(profile.getGenderText()).locationText(profile.getLocationText())
                .addressDetail(profile.getAddressDetail()).summary(profile.getSummary()).build());
        childStore.saveAll(resume.getId(), draft.children());
        return detail(resume);
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeDetailResponse get(Long id) {
        return detail(owned(id));
    }

    @Override
    @Transactional
    public ResumeDetailResponse update(Long id, UpdateResumeRequest request) {
        Resume resume = ownedForUpdate(id);
        if (resume.getResumeSource() == ResumeSource.UPLOADED) {
            throw new BadRequestException(ErrorMessage.RESUME_UPLOADED_READ_ONLY);
        }
        writeContent(resume, request);
        return detail(resume);
    }

    @Override
    @Transactional
    public ResumeDetailResponse rename(Long id, RenameResumeRequest request) {
        Resume resume = ownedForUpdate(id);
        resume.setTitle(request.getTitle().trim());
        return detail(resume);
    }

    @Override
    @Transactional
    public ResumeDetailResponse setPrimary(Long id) {
        User user = lockCurrentUser();
        Resume target = resumeRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_NOT_FOUND));
        resumeRepository.findByUser_IdAndPrimaryTrue(user.getId()).ifPresent(old -> old.setPrimary(false));
        resumeRepository.flush();
        target.setPrimary(true);
        return detail(target);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        User user = lockCurrentUser();
        Resume target = resumeRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_NOT_FOUND));
        boolean primary = target.isPrimary();
        target.setPrimary(false);
        resumeRepository.delete(target);
        resumeRepository.flush();
        if (primary) resumeRepository.findByUser_IdOrderByLastModifiedAtDesc(user.getId()).stream()
                .filter(other -> !other.getId().equals(id)).findFirst().ifPresent(other -> other.setPrimary(true));
    }

    @Override
    @Transactional
    public ResumeDetailResponse duplicate(Long id, DuplicateResumeRequest request) {
        User user = lockCurrentUser();
        Resume source = resumeRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_NOT_FOUND));
        if (source.getResumeSource() == ResumeSource.UPLOADED) {
            throw new BadRequestException(ErrorMessage.RESUME_UPLOADED_READ_ONLY);
        }
        requireCapacity(user.getId());
        String title = request == null || request.getTitle() == null || request.getTitle().isBlank()
                ? source.getTitle() + " (bản sao)" : request.getTitle().trim();
        if (title.length() > 150) throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
        Resume target = resumeRepository.save(Resume.builder().user(user).title(title).primary(false)
                .templateRevision(source.getTemplateRevision()).html(source.getHtml())
                .fullName(source.getFullName()).headline(source.getHeadline()).avatarFileId(source.getAvatarFileId())
                .email(source.getEmail()).phone(source.getPhone()).dateOfBirth(source.getDateOfBirth())
                .genderText(source.getGenderText()).locationText(source.getLocationText())
                .addressDetail(source.getAddressDetail()).summary(source.getSummary()).build());
        childStore.saveAll(target.getId(), childStore.loadAll(source.getId()));
        return detail(target);
    }

    @Override
    public String snapshot(Resume resume) {
        try {
            return SNAPSHOT_MAPPER.writeValueAsString(snapshotOf(resume));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize resume snapshot", exception);
        }
    }

    @Override
    public ResumeContentResponse renderSnapshot(String snapshot) {
        ResumeSnapshot data = readSnapshot(snapshot);
        ResumeTemplateRevision revision = data.getResumeSource() == ResumeSource.UPLOADED || data.getHtml() != null ? null
                : revisionRepository.findById(data.getTemplateRevisionId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
        CommonFile source = sourceFile(data);
        return content(data, revision).toBuilder()
                .sourceFile(source == null ? null : fileService.toFileResponse(source)).build();
    }

    @Override
    public CommonFile sourceFile(String snapshot) {
        return sourceFile(readSnapshot(snapshot));
    }

    private CommonFile sourceFile(ResumeSnapshot snapshot) {
        if (snapshot.getResumeSource() != ResumeSource.UPLOADED || snapshot.getSourceFileId() == null) {
            return null;
        }
        return fileRepository.findById(snapshot.getSourceFileId())
                .filter(file -> file.getType() == FileType.RESUME_SOURCE).orElse(null);
    }

    private ResumeSnapshot readSnapshot(String snapshot) {
        try {
            return SNAPSHOT_MAPPER.readValue(snapshot, ResumeSnapshot.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot deserialize resume snapshot", exception);
        }
    }

    private void writeContent(Resume resume, UpdateResumeRequest request) {
        ResumeTemplateRevision revision = revisionRepository.findById(request.getTemplateRevisionId())
                .orElseThrow(() -> new BadRequestException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
        if (!revision.getId().equals(resume.getTemplateRevision().getId()) && !revision.getTemplate().isActive()) {
            throw new BadRequestException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND);
        }
        validateSections(request);
        ResumeProfileDto profile = request.getProfile();
        validateAvatar(profile.getAvatarFileId());
        String email = text(profile.getEmail(), 100);
        String phone = text(profile.getPhone(), 20);
        if (email != null && !EMAIL.matcher(email).matches()
                || phone != null && !PHONE.matcher(phone).matches()) {
            throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
        }
        resume.setTemplateRevision(revision);
        resume.setHtml(request.getHtml());
        resume.setFullName(requiredText(profile.getFullName(), 100));
        resume.setHeadline(text(profile.getHeadline(), 150));
        resume.setAvatarFileId(profile.getAvatarFileId());
        resume.setEmail(email);
        resume.setPhone(phone);
        resume.setDateOfBirth(date(profile.getDateOfBirth()));
        resume.setGenderText(text(profile.getGenderText(), 50));
        resume.setLocationText(text(profile.getLocationText(), 150));
        resume.setAddressDetail(text(profile.getAddressDetail(), 255));
        resume.setSummary(profile.getSummary());
        childStore.deleteAll(resume.getId());
        childStore.saveAll(resume.getId(), request);
        // Child rows live outside the entity; touching the timestamp makes the save show up in lastSavedAt.
        resume.setLastModifiedAt(Instant.now());
    }

    private void validateSections(UpdateResumeRequest request) {
        checkCount(request.getExperiences(), ResumeSectionCode.EXPERIENCE);
        // The table allows a missing position for imported CVs; a saved CV must have one.
        if (request.getExperiences() != null && request.getExperiences().stream()
                .anyMatch(row -> row != null && (row.getPosition() == null || row.getPosition().isBlank()))) {
            throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
        }
        checkCount(request.getEducations(), ResumeSectionCode.EDUCATION);
        checkCount(request.getSkills(), ResumeSectionCode.SKILL);
        checkCount(request.getProjects(), ResumeSectionCode.PROJECT);
        checkCount(request.getCertificates(), ResumeSectionCode.CERTIFICATE);
        checkCount(request.getLanguages(), ResumeSectionCode.LANGUAGE);
        if (request.getSectionItems() == null) return;
        Set<ResumeSectionCode> seen = new HashSet<>();
        for (ResumeSectionGroupDto group : request.getSectionItems()) {
            if (group == null) throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
            ResumeSectionCode code = ResumeSectionCode.require(group.getSectionCode());
            if (!code.isGeneric() || !seen.add(code)
                    || group.getItems() == null || group.getItems().size() > code.getMaxItems()) {
                throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
            }
        }
    }

    private void checkCount(List<?> rows, ResumeSectionCode code) {
        if (rows != null && rows.size() > code.getMaxItems()) {
            throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
        }
    }

    private ResumeDetailResponse detail(Resume resume) {
        FileResponse sourceFile = resume.getSourceFileId() == null ? null : fileRepository
                .findById(resume.getSourceFileId()).map(fileService::toFileResponse).orElse(null);
        return ResumeDetailResponse.from(resume, content(snapshotOf(resume), resume.getTemplateRevision()), sourceFile);
    }

    private ResumeSnapshot snapshotOf(Resume resume) {
        return ResumeSnapshot.of(resume, childStore.loadAll(resume.getId()));
    }

    private ResumeContentResponse content(ResumeSnapshot snapshot, ResumeTemplateRevision revision) {
        if (snapshot.getResumeSource() == ResumeSource.UPLOADED) {
            return ResumeContentResponse.from(snapshot, null, List.of()).toBuilder()
                    .templateRevisionId(null).html(null).build();
        }
        String html = snapshot.getHtml() == null ? revision.getTemplateHtml() : snapshot.getHtml();
        List<ResumeSectionResponse> sections = ResumeHtmlInspector.sectionCodes(html).stream()
                .map(ResumeSectionCode::find).flatMap(java.util.Optional::stream)
                .map(ResumeSectionResponse::from).toList();
        return ResumeContentResponse.from(snapshot, snapshot.getHtml() == null ? html : null, sections);
    }

    private ResumeTemplateRevision selectableRevision(Long id) {
        if (id == null) {
            ResumeTemplate defaultTemplate = templateRepository.findFirstByActiveTrueAndCurrentRevisionIsNotNullOrderByIdAsc()
                    .orElseThrow(() -> new BadRequestException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
            return defaultTemplate.getCurrentRevision();
        }
        ResumeTemplateRevision revision = revisionRepository.findById(id)
                .orElseThrow(() -> new BadRequestException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
        if (!revision.getTemplate().isActive()) throw new BadRequestException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND);
        return revision;
    }

    private Resume owned(Long id) {
        return resumeRepository.findByIdAndUser_Id(id, currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_NOT_FOUND));
    }

    private Resume ownedForUpdate(Long id) {
        return resumeRepository.findOwnedForUpdate(id, currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_NOT_FOUND));
    }

    private Long currentUserId() { return userService.getCurrentUserLogin().getId(); }

    private User lockCurrentUser() {
        return userRepository.findByIdForUpdate(currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_NOT_FOUND));
    }

    private void requireCapacity(Long userId) {
        if (resumeRepository.countByUser_Id(userId) >= LIMIT) throw new BadRequestException(ErrorMessage.RESUME_LIMIT_EXCEEDED);
    }

    private String requiredText(String value, int max) {
        String result = text(value, max);
        if (result == null) throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
        return result;
    }

    private String text(String value, int max) {
        String result = value == null ? null : value.trim();
        if (result != null && result.length() > max) throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
        return result == null || result.isEmpty() ? null : result;
    }

    private LocalDate date(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            LocalDate result = LocalDate.parse(value);
            if (result.isAfter(LocalDate.now())) throw new BadRequestException(ErrorMessage.RESUME_DATE_INVALID);
            return result;
        } catch (RuntimeException ex) { throw new BadRequestException(ErrorMessage.RESUME_DATE_INVALID); }
    }

    private void validateAvatar(Long id) {
        if (id == null) return;
        var file = fileRepository.findById(id).orElseThrow(() -> new BadRequestException(ErrorMessage.RESUME_AVATAR_INVALID));
        if (file.getType() != FileType.RESUME_AVATAR || !currentUserId().equals(file.getOwnerUserId())) {
            throw new BadRequestException(ErrorMessage.RESUME_AVATAR_INVALID);
        }
    }
}
