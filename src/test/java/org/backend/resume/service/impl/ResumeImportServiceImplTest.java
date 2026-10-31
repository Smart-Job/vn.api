package org.backend.resume.service.impl;

import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.resume.dto.response.ResumeDetailResponse;
import org.backend.resume.service.ResumeService;
import org.backend.resume.service.parse.CvDraftReader;
import org.backend.resume.service.parse.ResumeDraft;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ResumeImportServiceImplTest {

    private final ResumeService resumeService = mock(ResumeService.class);
    private final CvDraftReader draftReader = mock(CvDraftReader.class);
    private final ResumeImportServiceImpl service = new ResumeImportServiceImpl(resumeService, draftReader);
    private final MockMultipartFile file = new MockMultipartFile("file", "BUI-DUY-TUNG-TopCV.vn-301026.231511.pdf",
            "application/pdf", "%PDF".getBytes());

    @Test
    void readsTheFileThenCreatesTheResumeNamedAfterIt() {
        ResumeDraft draft = ResumeDraft.builder().build();
        ResumeDetailResponse created = ResumeDetailResponse.builder().id(12L).build();
        when(draftReader.read(file)).thenReturn(draft);
        when(resumeService.createFromDraft("BUI-DUY-TUNG-TopCV.vn-301026.231511", draft, file)).thenReturn(created);

        assertThat(service.importFile(file)).isSameAs(created);
    }

    @Test
    void fullAccountIsRefusedBeforeTheFileIsRead() {
        doThrow(new BadRequestException(ErrorMessage.RESUME_LIMIT_EXCEEDED)).when(resumeService).ensureCapacity();

        assertThatThrownBy(() -> service.importFile(file)).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(draftReader);
        verify(resumeService, org.mockito.Mockito.never()).createFromDraft(any(), any(), any());
    }

    @Test
    void titleIsTheFileNameWithoutExtensionOrADefault() {
        assertThat(ResumeImportServiceImpl.title("C:\\Users\\a\\CV Backend.docx")).isEqualTo("CV Backend");
        assertThat(ResumeImportServiceImpl.title(".pdf")).isEqualTo(".pdf");
        assertThat(ResumeImportServiceImpl.title(null)).isEqualTo("CV từ file");
        assertThat(ResumeImportServiceImpl.title("x".repeat(200) + ".pdf")).hasSize(150);
    }
}
