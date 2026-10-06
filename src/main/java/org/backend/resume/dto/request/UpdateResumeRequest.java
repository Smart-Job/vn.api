package org.backend.resume.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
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

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateResumeRequest {

    @NotNull
    private Integer baseVersionNo;

    @NotNull
    private Long templateRevisionId;

    @NotBlank
    private String html;

    @NotNull
    @Valid
    private ResumeProfileDto profile;

    private List<@Valid ResumeLinkDto> links;

    private List<@Valid ResumeExperienceDto> experiences;

    private List<@Valid ResumeEducationDto> educations;

    private List<@Valid ResumeSkillDto> skills;

    private List<@Valid ResumeProjectDto> projects;

    private List<@Valid ResumeCertificateDto> certificates;

    private List<@Valid ResumeLanguageDto> languages;

    private List<@Valid ResumeSectionGroupDto> sectionItems;
}
