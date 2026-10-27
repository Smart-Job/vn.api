package org.backend.home.service;

import lombok.RequiredArgsConstructor;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.lookup.service.JobCategoryCatalog;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.dto.ResumeExperienceDto;
import org.backend.resume.dto.ResumeSkillDto;
import org.backend.resume.entity.Resume;
import org.backend.resume.repository.ResumeChildStore;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Turns a resume into what the home ranking needs: its free text plus the POST_SKILL and
 * POST_JOB_POSITION codes it names, so open posts can be looked up by code instead of scanned.
 */
@Component
@RequiredArgsConstructor
public class CandidateProfileResolver {

    private final ResumeChildStore resumeChildStore;
    private final LookupValueRepository lookupValueRepository;
    private final JobCategoryCatalog jobCategoryCatalog;

    public Profile resolve(Resume resume) {
        ResumeChildrenDto children = resumeChildStore.loadAll(resume.getId());
        List<ResumeExperienceDto> experiences = children.getExperiences() == null ? List.of() : children.getExperiences();
        List<String> skills = children.getSkills() == null ? List.of()
                : children.getSkills().stream().map(ResumeSkillDto::getName).filter(StringUtils::hasText).toList();
        List<String> positions = experiences.stream().map(ResumeExperienceDto::getPosition)
                .filter(StringUtils::hasText).toList();
        List<String> titles = new ArrayList<>(positions);
        if (StringUtils.hasText(resume.getHeadline())) {
            titles.add(resume.getHeadline());
        }

        Set<String> skillCodes = new LinkedHashSet<>();
        for (LookupValue skill : activeValues(LookupTypes.POST_SKILL)) {
            List<String> variants = variants(skill);
            if (skills.stream().anyMatch(own -> JobMatchScorer.matchesSkill(own, variants))) {
                skillCodes.add(skill.getCode().toUpperCase(Locale.ROOT));
            }
        }
        Set<String> positionCodes = new LinkedHashSet<>();
        for (LookupValue position : activeValues(LookupTypes.POST_JOB_POSITION)) {
            if (JobMatchScorer.matchesPosition(titles, variants(position))) {
                positionCodes.add(position.getCode().toUpperCase(Locale.ROOT));
            }
        }
        Set<String> categoryPositionCodes = new LinkedHashSet<>();
        for (JobCategoryCatalog.JobCategory category : jobCategoryCatalog.categories()) {
            if (category.jobPositionCodes().stream().anyMatch(positionCodes::contains)) {
                categoryPositionCodes.addAll(category.jobPositionCodes());
            }
        }

        double years = JobMatchScorer.experienceYears(experiences.stream()
                .map(row -> new JobMatchScorer.ExperienceRange(row.getStartDate(), row.getEndDate(), row.getCurrent()))
                .toList(), YearMonth.now(ZoneOffset.UTC));
        JobMatchScorer.Candidate candidate = new JobMatchScorer.Candidate(skills, resume.getHeadline(), positions,
                resume.getLocationText(), years, Set.copyOf(positionCodes), Set.copyOf(categoryPositionCodes));
        return new Profile(resume.getId(), resume.getTitle(), candidate, Set.copyOf(skillCodes));
    }

    private List<LookupValue> activeValues(String type) {
        return lookupValueRepository.findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc(type);
    }

    private static List<String> variants(LookupValue value) {
        return java.util.stream.Stream.of(value.getCode(), value.getName(), value.getNameEn())
                .filter(Objects::nonNull).toList();
    }

    /** {@code skillCodes} are the POST_SKILL codes the CV names. */
    public record Profile(Long resumeId, String resumeTitle, JobMatchScorer.Candidate candidate,
                          Set<String> skillCodes) {
    }
}
