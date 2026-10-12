package org.backend.resume.service;

import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.*;
import org.backend.common.response.PageResponse;

public interface ResumeService {
    PageResponse<ResumeSummaryResponse> search(ResumeFilterRequest request);
    ResumeDetailResponse create(CreateResumeRequest request);
    ResumeDetailResponse get(Long id);
    ResumeDetailResponse update(Long id, UpdateResumeRequest request);
    ResumeDetailResponse rename(Long id, RenameResumeRequest request);
    ResumeDetailResponse setPrimary(Long id);
    void delete(Long id);
    ResumeDetailResponse duplicate(Long id, DuplicateResumeRequest request);
    PageResponse<ResumeVersionListResponse> searchVersions(Long id, ResumeVersionFilterRequest request);
    ResumeVersionResponse version(Long id, int versionNo);
    ResumeVersionResponse versionSnapshot(Long versionId);
    ResumeDetailResponse restore(Long id, int versionNo, RestoreResumeRequest request);
}
