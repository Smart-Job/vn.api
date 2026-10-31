package org.backend.resume.service;

import org.backend.resume.dto.response.ResumeDetailResponse;
import org.springframework.web.multipart.MultipartFile;

public interface ResumeImportService {
    ResumeDetailResponse importFile(MultipartFile file);
}
