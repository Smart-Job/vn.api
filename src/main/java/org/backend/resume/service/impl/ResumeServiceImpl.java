package org.backend.resume.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.file.enums.FileType;
import org.backend.file.repository.CommonFileRepository;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.dto.*;
import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.*;
import org.backend.resume.entity.*;
import org.backend.resume.enums.ResumeSectionCode;
import org.backend.resume.repository.*;
import org.backend.resume.service.ResumeService;
import org.backend.resume.util.ResumeHtmlInspector;
import org.backend.resume.util.ResumePagination;
import org.backend.user.entity.User;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserService;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ResumeServiceImpl implements ResumeService {
    private static final int LIMIT = 10;
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PHONE = Pattern.compile("^[+0-9 ]+$");

    private final ResumeRepository resumeRepository;
    private final ResumeVersionRepository versionRepository;
    private final ResumeTemplateRepository templateRepository;
    private final ResumeTemplateRevisionRepository revisionRepository;
    private final CommonFileRepository fileRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final ResumeChildStore childStore;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ResumeSummaryResponse> search(ResumeFilterRequest request) {
        ResumeFilterRequest filter = request == null ? new ResumeFilterRequest() : request;
        String templateCode = filter.getTemplateCode() == null || filter.getTemplateCode().isBlank()
                ? null : filter.getTemplateCode().trim().toLowerCase(Locale.ROOT);
        return PageResponse.from(resumeRepository.searchOwned(
                currentUserId(), ResumePagination.keyword(filter.getKeyword()), filter.getPrimary(), templateCode,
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
                .title(request.getTitle().trim()).primary(first).build());
        ResumeVersion version = versionRepository.save(ResumeVersion.builder()
                .resume(resume).versionNo(1).templateRevision(revision)
                .fullName(user.getFullName()).email(user.getEmail()).build());
        resume.setCurrentVersion(version);
        return detail(resume, version);
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeDetailResponse get(Long id) {
        Resume resume = owned(id);
        return detail(resume, resume.getCurrentVersion());
    }

    @Override
    @Transactional
    public ResumeDetailResponse update(Long id, UpdateResumeRequest request) {
        Resume resume = ownedForUpdate(id);
        requireCurrentVersion(resume, request.getBaseVersionNo());
        ResumeVersion version = writeVersion(resume, request);
        return detail(resume, version);
    }

    @Override
    @Transactional
    public ResumeDetailResponse rename(Long id, RenameResumeRequest request) {
        Resume resume = ownedForUpdate(id);
        resume.setTitle(request.getTitle().trim());
        return detail(resume, resume.getCurrentVersion());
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
        return detail(target, target.getCurrentVersion());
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
        requireCapacity(user.getId());
        Resume source = resumeRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_NOT_FOUND));
        String title = request == null || request.getTitle() == null || request.getTitle().isBlank()
                ? source.getTitle() + " (bản sao)" : request.getTitle().trim();
        if (title.length() > 150) throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
        Resume target = resumeRepository.save(Resume.builder().user(user).title(title).primary(false).build());
        ResumeVersion copied = copyVersion(source.getCurrentVersion(), target, 1, null);
        target.setCurrentVersion(copied);
        return detail(target, copied);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ResumeVersionListResponse> searchVersions(Long id, ResumeVersionFilterRequest request) {
        ResumeVersionFilterRequest filter = request == null ? new ResumeVersionFilterRequest() : request;
        if (filter.getMinVersionNo() != null && filter.getMaxVersionNo() != null
                && filter.getMinVersionNo() > filter.getMaxVersionNo()) {
            throw new BadRequestException(ErrorMessage.COMMON_VALIDATION_FAILED);
        }
        Resume resume = owned(id);
        Long currentId = resume.getCurrentVersion().getId();
        return PageResponse.from(versionRepository.search(
                id, filter.getMinVersionNo(), filter.getMaxVersionNo(), filter.getRestored(),
                ResumePagination.pageable(filter, Sort.by(Sort.Direction.DESC, "versionNo")))
                .map(version -> ResumeVersionListResponse.from(version, currentId.equals(version.getId()))));
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeVersionResponse version(Long id, int versionNo) {
        return versionData(requireVersion(owned(id), versionNo));
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeVersionResponse versionSnapshot(Long versionId) {
        return versionData(versionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_VERSION_NOT_FOUND)));
    }

    @Override
    @Transactional
    public ResumeDetailResponse restore(Long id, int versionNo, RestoreResumeRequest request) {
        Resume resume = ownedForUpdate(id);
        requireCurrentVersion(resume, request.getBaseVersionNo());
        ResumeVersion source = requireVersion(resume, versionNo);
        ResumeVersion copy = copyVersion(source, resume, resume.getCurrentVersion().getVersionNo() + 1, versionNo);
        resume.setCurrentVersion(copy);
        return detail(resume, copy);
    }

    private ResumeVersion writeVersion(Resume resume, UpdateResumeRequest request) {
        ResumeVersion previous = resume.getCurrentVersion();
        ResumeTemplateRevision revision = revisionRepository.findById(request.getTemplateRevisionId())
                .orElseThrow(() -> new BadRequestException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
        if (!revision.getId().equals(previous.getTemplateRevision().getId()) && !revision.getTemplate().isActive()) {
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
        ResumeVersion version = versionRepository.save(ResumeVersion.builder()
                .resume(resume).versionNo(previous.getVersionNo() + 1)
                .templateRevision(revision).html(request.getHtml())
                .fullName(requiredText(profile.getFullName(), 100)).headline(text(profile.getHeadline(), 150))
                .avatarFileId(profile.getAvatarFileId()).email(email).phone(phone)
                .dateOfBirth(date(profile.getDateOfBirth()))
                .genderText(text(profile.getGenderText(), 50))
                .locationText(text(profile.getLocationText(), 150))
                .addressDetail(text(profile.getAddressDetail(), 255))
                .summary(profile.getSummary()).build());
        childStore.saveAll(version.getId(), request);
        resume.setCurrentVersion(version);
        return version;
    }

    private ResumeVersion copyVersion(ResumeVersion source, Resume target, int number, Integer restoredFrom) {
        ResumeChildrenDto children = childStore.loadAll(source.getId());
        ResumeVersion copy = versionRepository.save(ResumeVersion.builder()
                .resume(target).versionNo(number).restoredFromVersionNo(restoredFrom)
                .templateRevision(source.getTemplateRevision()).html(source.getHtml())
                .fullName(source.getFullName()).headline(source.getHeadline()).avatarFileId(source.getAvatarFileId())
                .email(source.getEmail()).phone(source.getPhone()).dateOfBirth(source.getDateOfBirth())
                .genderText(source.getGenderText()).locationText(source.getLocationText())
                .addressDetail(source.getAddressDetail()).summary(source.getSummary()).build());
        childStore.saveAll(copy.getId(), children);
        return copy;
    }

    private void validateSections(UpdateResumeRequest request) {
        checkCount(request.getExperiences(), ResumeSectionCode.EXPERIENCE);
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

    private ResumeDetailResponse detail(Resume resume, ResumeVersion version) {
        return ResumeDetailResponse.from(resume, versionData(version));
    }

    private ResumeVersionResponse versionData(ResumeVersion version) {
        String html = version.getHtml() == null ? version.getTemplateRevision().getTemplateHtml() : version.getHtml();
        List<ResumeSectionResponse> sections = ResumeHtmlInspector.sectionCodes(html).stream()
                .map(ResumeSectionCode::find).flatMap(java.util.Optional::stream)
                .map(ResumeSectionResponse::from).toList();
        return ResumeVersionResponse.from(version, childStore.loadAll(version.getId()), sections);
    }

    private ResumeTemplateRevision selectableRevision(Long id) {
        if (id == null) {
            ResumeTemplate basic = templateRepository.findByCode("basic")
                    .orElseThrow(() -> new BadRequestException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND));
            if (!basic.isActive() || basic.getCurrentRevision() == null) throw new BadRequestException(ErrorMessage.RESUME_TEMPLATE_NOT_FOUND);
            return basic.getCurrentRevision();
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

    private ResumeVersion requireVersion(Resume resume, int number) {
        return versionRepository.findByResume_IdAndVersionNo(resume.getId(), number)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_VERSION_NOT_FOUND));
    }

    private void requireCurrentVersion(Resume resume, int baseVersionNo) {
        if (resume.getCurrentVersion().getVersionNo() != baseVersionNo) {
            throw new ConflictException(ErrorMessage.RESUME_VERSION_CONFLICT);
        }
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
