package org.backend.resume.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResumeChildrenDto {

    private List<ResumeLinkDto> links;

    private List<ResumeExperienceDto> experiences;

    private List<ResumeEducationDto> educations;

    private List<ResumeSkillDto> skills;

    private List<ResumeProjectDto> projects;

    private List<ResumeCertificateDto> certificates;

    private List<ResumeLanguageDto> languages;

    private List<ResumeSectionGroupDto> sectionItems;
}
