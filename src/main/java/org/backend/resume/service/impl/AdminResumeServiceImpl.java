package org.backend.resume.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.resume.dto.response.ResumeDetailResponse;
import org.backend.resume.dto.response.ResumeSummaryResponse;
import org.backend.resume.entity.Resume;
import org.backend.resume.repository.ResumeRepository;
import org.backend.resume.service.AdminResumeService;
import org.backend.resume.service.ResumeService;
import org.backend.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminResumeServiceImpl implements AdminResumeService {

    private final ResumeRepository resumeRepository;
    private final UserRepository userRepository;
    private final ResumeService resumeService;

    @Override
    @Transactional(readOnly = true)
    public List<ResumeSummaryResponse> getUserResumes(Long userId) {
        ensureUserExists(userId);
        return resumeRepository.findByUser_IdOrderByLastModifiedAtDesc(userId)
                .stream()
                .map(ResumeSummaryResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeDetailResponse getUserResume(Long userId, Long resumeId) {
        ensureUserExists(userId);
        Resume resume = resumeRepository.findByIdAndUser_Id(resumeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_NOT_FOUND));

        return ResumeDetailResponse.from(
                resume,
                resumeService.renderSnapshot(resumeService.snapshot(resume)));
    }

    private void ensureUserExists(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException(ErrorMessage.USER_NOT_FOUND);
        }
    }
}
