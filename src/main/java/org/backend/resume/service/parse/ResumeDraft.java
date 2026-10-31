package org.backend.resume.service.parse;

import lombok.AllArgsConstructor;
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

import java.util.List;

/**
 * Resume content read from an uploaded CV. Values already fit the save rules, except that a field the CV did
 * not have stays null: profile.fullName (the import falls back to the account name) and experiences[].position
 * (the user fills it in before the CV can be saved and used to apply).
 */
@Getter
@Builder
@AllArgsConstructor
public class ResumeDraft {

    private ResumeProfileDto profile;

    private List<ResumeLinkDto> links;

    private List<ResumeExperienceDto> experiences;

    private List<ResumeEducationDto> educations;

    private List<ResumeSkillDto> skills;

    private List<ResumeProjectDto> projects;

    private List<ResumeCertificateDto> certificates;

    private List<ResumeLanguageDto> languages;

    private List<ResumeSectionGroupDto> sectionItems;

    public ResumeChildrenDto children() {
        return new ResumeChildrenDto(links, experiences, educations, skills, projects, certificates, languages,
                sectionItems);
    }
}
