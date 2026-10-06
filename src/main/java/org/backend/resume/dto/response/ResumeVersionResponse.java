package org.backend.resume.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.resume.dto.ResumeCertificateDto;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.dto.ResumeEducationDto;
import org.backend.resume.dto.ResumeExperienceDto;
import org.backend.resume.dto.ResumeLanguageDto;
import org.backend.resume.dto.ResumeLinkDto;
import org.backend.resume.dto.ResumeProfileDto;
import org.backend.resume.dto.ResumeProjectDto;
import org.backend.resume.dto.ResumeSectionGroupDto;
import org.backend.resume.dto.ResumeSkillDto;
import org.backend.resume.entity.ResumeVersion;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
public class ResumeVersionResponse {
    private int versionNo;
    private Instant createdAt;
    private Integer restoredFromVersionNo;
    private Long templateRevisionId;
    private String html;
    private String templateHtml;
    private List<ResumeSectionResponse> sectionDefinitions;
    private ResumeProfileDto profile;
    private List<ResumeLinkDto> links;
    private List<ResumeExperienceDto> experiences;
    private List<ResumeEducationDto> educations;
    private List<ResumeSkillDto> skills;
    private List<ResumeProjectDto> projects;
    private List<ResumeCertificateDto> certificates;
    private List<ResumeLanguageDto> languages;
    private List<ResumeSectionGroupDto> sectionItems;

    public static ResumeVersionResponse from(ResumeVersion version, ResumeChildrenDto children,
                                              List<ResumeSectionResponse> sections) {
        return ResumeVersionResponse.builder()
                .versionNo(version.getVersionNo()).createdAt(version.getCreatedAt())
                .restoredFromVersionNo(version.getRestoredFromVersionNo())
                .templateRevisionId(version.getTemplateRevision().getId())
                .html(version.getHtml())
                .templateHtml(version.getHtml() == null ? version.getTemplateRevision().getTemplateHtml() : null)
                .sectionDefinitions(sections)
                .profile(new ResumeProfileDto(version.getFullName(), version.getHeadline(),
                        version.getAvatarFileId(), version.getEmail(), version.getPhone(),
                        version.getDateOfBirth() == null ? null : version.getDateOfBirth().toString(),
                        version.getGenderText(), version.getLocationText(), version.getAddressDetail(),
                        version.getSummary()))
                .links(children.getLinks()).experiences(children.getExperiences()).educations(children.getEducations())
                .skills(children.getSkills()).projects(children.getProjects())
                .certificates(children.getCertificates()).languages(children.getLanguages())
                .sectionItems(children.getSectionItems()).build();
    }
}
