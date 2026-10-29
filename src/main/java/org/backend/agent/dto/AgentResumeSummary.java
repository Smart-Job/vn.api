package org.backend.agent.dto;

import org.backend.home.service.CandidateProfileResolver;

import java.util.List;

/** Những gì về CV đính kèm được đưa cho model: đủ để tìm việc, không có email/số điện thoại. */
public record AgentResumeSummary(Long id, String title, String headline, List<String> positions, List<String> skills,
                                 String location, double experienceYears) {

    public static AgentResumeSummary from(CandidateProfileResolver.Profile profile) {
        var candidate = profile.candidate();
        return new AgentResumeSummary(profile.resumeId(), profile.resumeTitle(), candidate.headline(),
                candidate.positions(), candidate.skills(), candidate.location(),
                Math.round(candidate.experienceYears() * 10) / 10.0);
    }
}
