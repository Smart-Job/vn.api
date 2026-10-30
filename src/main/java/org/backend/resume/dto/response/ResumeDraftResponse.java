package org.backend.resume.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.backend.resume.dto.ResumeCertificateDto;
import org.backend.resume.dto.ResumeEducationDto;
import org.backend.resume.dto.ResumeExperienceDto;
import org.backend.resume.dto.ResumeLanguageDto;
import org.backend.resume.dto.ResumeLinkDto;
import org.backend.resume.dto.ResumeProfileDto;
import org.backend.resume.dto.ResumeProjectDto;
import org.backend.resume.dto.ResumeSectionGroupDto;
import org.backend.resume.dto.ResumeSkillDto;

import java.util.List;

/**
 * Resume content read from an uploaded CV, shaped like {@code UpdateResumeRequest} without html and template.
 * Values already fit the save rules, but a required field the CV did not have (e.g. a position) stays null
 * for the user to fill in.
 */
@Getter
@Builder
@AllArgsConstructor
public class ResumeDraftResponse {

    private ResumeProfileDto profile;

    private List<ResumeLinkDto> links;

    private List<ResumeExperienceDto> experiences;

    private List<ResumeEducationDto> educations;

    private List<ResumeSkillDto> skills;

    private List<ResumeProjectDto> projects;

    private List<ResumeCertificateDto> certificates;

    private List<ResumeLanguageDto> languages;

    private List<ResumeSectionGroupDto> sectionItems;
}
