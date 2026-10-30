package org.backend.resume.service;

import org.backend.resume.dto.response.ResumeDraftResponse;
import org.springframework.web.multipart.MultipartFile;

public interface ResumeParseService {
    ResumeDraftResponse parse(MultipartFile file);
}
