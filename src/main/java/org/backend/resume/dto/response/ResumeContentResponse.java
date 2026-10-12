package org.backend.resume.dto.response;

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
import org.backend.resume.dto.ResumeSnapshot;

import java.util.List;

@Getter
@Builder
public class ResumeContentResponse {
    private int versionNo;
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

    public static ResumeContentResponse from(ResumeSnapshot snapshot, String templateHtml,
                                             List<ResumeSectionResponse> sections) {
        return ResumeContentResponse.builder()
                .versionNo(snapshot.getVersionNo())
                .templateRevisionId(snapshot.getTemplateRevisionId())
                .html(snapshot.getHtml())
                .templateHtml(templateHtml)
                .sectionDefinitions(sections)
                .profile(snapshot.getProfile())
                .links(snapshot.getLinks()).experiences(snapshot.getExperiences()).educations(snapshot.getEducations())
                .skills(snapshot.getSkills()).projects(snapshot.getProjects())
                .certificates(snapshot.getCertificates()).languages(snapshot.getLanguages())
                .sectionItems(snapshot.getSectionItems()).build();
    }
}
