package org.backend.application.service;

import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.request.ApplicationNoteRequest;
import org.backend.application.dto.request.SendOfferRequest;
import org.backend.application.dto.request.UpdateApplicationStatusRequest;
import org.backend.application.dto.response.ApplicationHistoryResponse;
import org.backend.application.dto.response.ApplicationNoteResponse;
import org.backend.application.dto.response.ApplicationOverviewResponse;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.common.response.PageResponse;
import org.backend.file.entity.CommonFile;
import org.backend.resume.dto.response.ResumeContentResponse;

import java.time.Instant;
import java.util.List;

public interface EmployerApplicationService {
    PageResponse<ApplicationResponse> search(ApplicationFilterRequest request);
    ApplicationOverviewResponse overview(Long postId, Integer recruitmentRound, String keyword,
                                         Instant appliedFrom, Instant appliedTo);
    ApplicationResponse get(Long id);
    ResumeContentResponse resume(Long id);
    CommonFile sourceFile(Long id);
    ApplicationResponse updateStatus(Long id, UpdateApplicationStatusRequest request);

    /**
     * Gửi / gửi lại đề nghị làm việc. Đơn INTERVIEW đủ điều kiện thì chuyển luôn sang OFFER; đơn OFFER thì ghi đè
     * đề nghị đang chờ (ví dụ gia hạn phản hồi).
     */
    ApplicationResponse sendOffer(Long id, SendOfferRequest request);
    List<ApplicationHistoryResponse> histories(Long id);
    List<ApplicationNoteResponse> notes(Long id);
    ApplicationNoteResponse createNote(Long id, ApplicationNoteRequest request);
    ApplicationNoteResponse updateNote(Long id, Long noteId, ApplicationNoteRequest request);
    void deleteNote(Long id, Long noteId);
}
