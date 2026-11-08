package org.backend.support.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.support.config.SupportEnabled;
import org.backend.support.dto.SupportRequests.*;
import org.backend.support.dto.SupportResponses.*;
import org.backend.support.model.SupportTypes.*;
import org.backend.support.service.SupportService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;

@RestController
@SupportEnabled
@RequestMapping("/api/v1/support")
@PreAuthorize("isAuthenticated()")
@Tag(name="Support - Requester",description="Support owned by the authenticated Employer/Jobseeker account; no company-wide chat access")
public class SupportRequesterController {
    private final SupportService service;
    public SupportRequesterController(SupportService service) { this.service=service; }

    @GetMapping("/conversations")
    @Operation(summary="List my support conversations",description="Owner scope; lastActivityAt DESC/id DESC. Reading does not mark messages read.")
    public ApiResponse<PageResponse<RequesterConversation>> list(@RequestParam(defaultValue="ALL") StatusGroup statusGroup,@RequestParam(required=false) Category category,
        @RequestParam(required=false) Instant activityFrom,@RequestParam(required=false) Instant activityTo,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.requesterList(statusGroup,category,activityFrom,activityTo,page,size));
    }
    @PostMapping("/conversations")
    @Operation(summary="Open a support request",description="Atomically saves the first message and CREATED event. At most one unresolved request per account. Preserve commandId for retries.")
    public ApiResponse<CommandResult<RequesterSnapshot,RequesterEvent>> create(@Valid @RequestBody Create body) {
        return ApiResponse.success(service.requesterCommand(Action.CREATE,null,body));
    }
    @GetMapping("/conversations/{conversationId}")
    @Operation(summary="Get my support conversation",description="Only its owner can read. Messages/events are paged separately; no internal Admin IDs or permissions are returned.")
    public ApiResponse<RequesterConversation> detail(@PathVariable String conversationId) { return ApiResponse.success(service.requesterDetail(conversationId)); }
    @GetMapping("/conversations/{conversationId}/messages")
    @Operation(summary="Get my support messages",description="Exclusive beforeSeq/afterSeq; only one cursor. All pages ASC, limit 1..100. No cursor selects latest; afterSeq selects next newer page without skipping.")
    public ApiResponse<CursorPage<Message>> messages(@PathVariable String conversationId,@RequestParam(required=false) String beforeSeq,@RequestParam(required=false) String afterSeq,@RequestParam(defaultValue="50") int limit) {
        return ApiResponse.success(service.messages(Mode.REQUESTER,conversationId,beforeSeq,afterSeq,limit));
    }
    @PostMapping("/conversations/{conversationId}/messages")
    @Operation(summary="Send my support message",description="Owner only, OPEN/IN_PROGRESS and current stateVersion. Sender is derived from the session. Same commandId/body does not create a duplicate.")
    public ApiResponse<CommandResult<RequesterSnapshot,RequesterEvent>> send(@PathVariable String conversationId,@Valid @RequestBody Send body) {
        return ApiResponse.success(service.requesterCommand(Action.SEND,conversationId,body));
    }
    @PutMapping("/conversations/{conversationId}/read-state")
    @Operation(summary="Advance my read cursor",description="Only the supplied loaded/displayed message seq is marked. A stale tab cannot decrease the cursor or mark later arrivals read.")
    public ApiResponse<org.backend.support.dto.SupportResponses.ReadState> read(@PathVariable String conversationId,@Valid @RequestBody org.backend.support.dto.SupportRequests.ReadState body) {
        return ApiResponse.success(service.markRead(Mode.REQUESTER,conversationId,body));
    }
    @GetMapping("/conversations/{conversationId}/events")
    @Operation(summary="Get my support lifecycle history",description="Separate event seq cursor. Excludes internal Admin IDs and does not add message unread counts.")
    public ApiResponse<CursorPage<RequesterEvent>> events(@PathVariable String conversationId,@RequestParam(required=false) String beforeSeq,@RequestParam(required=false) String afterSeq,@RequestParam(defaultValue="50") int limit) {
        return ApiResponse.success(service.requesterEvents(conversationId,beforeSeq,afterSeq,limit));
    }
    @PostMapping("/conversations/{conversationId}/reopen")
    @Operation(summary="Reopen my resolved support request",description="Requires a new message and no other unresolved request. Clears assignment but preserves history and each reader cursor.")
    public ApiResponse<CommandResult<RequesterSnapshot,RequesterEvent>> reopen(@PathVariable String conversationId,@Valid @RequestBody Reopen body) {
        return ApiResponse.success(service.requesterCommand(Action.REOPEN,conversationId,body));
    }
    @GetMapping("/summary")
    @Operation(summary="Get my support summary",description="Active request and own unread totals across all owned history, including resolved conversations.")
    public ApiResponse<RequesterSummary> summary() { return ApiResponse.success(service.requesterSummary()); }
}
