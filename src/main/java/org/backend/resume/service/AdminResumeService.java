package org.backend.resume.service;

import org.backend.resume.dto.response.ResumeDetailResponse;
import org.backend.resume.dto.response.ResumeSummaryResponse;

import java.util.List;

public interface AdminResumeService {

    List<ResumeSummaryResponse> getUserResumes(Long userId);

    ResumeDetailResponse getUserResume(Long userId, Long resumeId);
}
