package org.backend.resume.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.resume.entity.Resume;
import org.backend.resume.enums.ResumeSource;

import java.util.List;

/**
 * Frozen copy of a resume's content. Applications store it as JSON, so fields may only be added;
 * renaming or removing one breaks snapshots that were already saved.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ResumeSnapshot {
    public static final int SCHEMA_VERSION = 2;

    private int schemaVersion;
    private Long templateRevisionId;
    private String html;
    private ResumeSource resumeSource;
    private Long sourceFileId;
    private ResumeProfileDto profile;
    private List<ResumeLinkDto> links;
    private List<ResumeExperienceDto> experiences;
    private List<ResumeEducationDto> educations;
    private List<ResumeSkillDto> skills;
    private List<ResumeProjectDto> projects;
    private List<ResumeCertificateDto> certificates;
    private List<ResumeLanguageDto> languages;
    private List<ResumeSectionGroupDto> sectionItems;

    public static ResumeSnapshot of(Resume resume, ResumeChildrenDto children) {
        return ResumeSnapshot.builder()
                .schemaVersion(SCHEMA_VERSION)
                .templateRevisionId(resume.getResumeSource() == ResumeSource.UPLOADED
                        || resume.getTemplateRevision() == null ? null : resume.getTemplateRevision().getId())
                .html(resume.getResumeSource() == ResumeSource.UPLOADED ? null : resume.getHtml())
                .resumeSource(resume.getResumeSource())
                .sourceFileId(resume.getSourceFileId())
                .profile(new ResumeProfileDto(resume.getFullName(), resume.getHeadline(),
                        resume.getAvatarFileId(), resume.getEmail(), resume.getPhone(),
                        resume.getDateOfBirth() == null ? null : resume.getDateOfBirth().toString(),
                        resume.getGenderText(), resume.getLocationText(), resume.getAddressDetail(),
                        resume.getSummary()))
                .links(children.getLinks()).experiences(children.getExperiences()).educations(children.getEducations())
                .skills(children.getSkills()).projects(children.getProjects())
                .certificates(children.getCertificates()).languages(children.getLanguages())
                .sectionItems(children.getSectionItems()).build();
    }
}
