package org.backend.resume.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.resume.dto.response.ResumeDetailResponse;
import org.backend.resume.service.ResumeImportService;
import org.backend.resume.service.ResumeService;
import org.backend.resume.service.parse.CvDraftReader;
import org.backend.resume.service.parse.ResumeDraft;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * Creates a resume from an uploaded CV file. Not transactional on purpose: reading the file with Gemini takes
 * seconds, and the resume is created afterwards in one short transaction that locks the user row.
 */
@Service
@RequiredArgsConstructor
public class ResumeImportServiceImpl implements ResumeImportService {

    private static final int TITLE_MAX = 150;
    private static final String DEFAULT_TITLE = "CV từ file";

    private final ResumeService resumeService;
    private final CvDraftReader draftReader;

    @Override
    public ResumeDetailResponse importFile(MultipartFile file) {
        // Checked before the Gemini call so a full account does not spend one; checked again under the lock.
        resumeService.ensureCapacity();
        ResumeDraft draft = draftReader.read(file);
        return resumeService.createFromDraft(title(file.getOriginalFilename()), draft, file);
    }

    /** The file name without its extension, so the user recognises the CV they uploaded. */
    static String title(String fileName) {
        if (!StringUtils.hasText(fileName)) return DEFAULT_TITLE;
        String name = StringUtils.getFilename(fileName.replace('\\', '/'));
        int dot = name == null ? -1 : name.lastIndexOf('.');
        String title = (dot > 0 ? name.substring(0, dot) : name == null ? "" : name).trim();
        if (title.isEmpty()) return DEFAULT_TITLE;
        return title.length() > TITLE_MAX ? title.substring(0, TITLE_MAX).trim() : title;
    }
}
