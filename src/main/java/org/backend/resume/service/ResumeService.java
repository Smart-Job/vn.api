package org.backend.resume.service;

import org.backend.file.entity.CommonFile;
import org.backend.resume.dto.request.*;
import org.backend.resume.dto.response.*;
import org.backend.resume.entity.Resume;
import org.backend.common.response.PageResponse;
import org.backend.resume.service.parse.ResumeDraft;
import org.springframework.web.multipart.MultipartFile;

public interface ResumeService {
    PageResponse<ResumeSummaryResponse> search(ResumeFilterRequest request);
    ResumeDetailResponse create(CreateResumeRequest request);
    void ensureCapacity();
    ResumeDetailResponse createFromDraft(String title, ResumeDraft draft, MultipartFile sourceFile);
    void ensureCanCreate(Long templateRevisionId);
    ResumeDetailResponse createFromDescription(String title, ResumeDraft draft, Long templateRevisionId);
    ResumeDetailResponse get(Long id);
    ResumeDetailResponse update(Long id, UpdateResumeRequest request);
    ResumeDetailResponse rename(Long id, RenameResumeRequest request);
    ResumeDetailResponse setPrimary(Long id);
    void delete(Long id);
    ResumeDetailResponse duplicate(Long id, DuplicateResumeRequest request);
    String snapshot(Resume resume);
    ResumeContentResponse renderSnapshot(String snapshot);
    CommonFile sourceFile(String snapshot);
}
