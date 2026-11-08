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
import org.backend.user.enums.UserRole;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;

@RestController
@SupportEnabled
@RequestMapping("/api/v1/admin/support")
@Tag(name="Support - Admin",description="Actual ADMIN account, support_read and action-specific permissions/assignment. Support grants no CV/application access.")
public class SupportAdminController {
    private final SupportService service;
    public SupportAdminController(SupportService service) { this.service=service; }
    @GetMapping("/conversations")
    @PreAuthorize("hasAuthority('support_read')")
    @Operation(summary="List the support inbox",description="OPEN orders oldest queue entry first; other views newest activity first. MINE is own IN_PROGRESS. Unread covers unassigned OPEN requests for every Admin and IN_PROGRESS requests assigned to this Admin.")
    public ApiResponse<PageResponse<AdminConversation>> list(@RequestParam(defaultValue="ALL") View view,@RequestParam(required=false) UserRole requesterType,
        @RequestParam(required=false) Category category,@RequestParam(required=false) String keyword,
        @RequestParam(required=false) Instant activityFrom,@RequestParam(required=false) Instant activityTo,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.adminList(view,requesterType,category,keyword,activityFrom,activityTo,page,size));
    }
    @GetMapping("/conversations/{conversationId}")
    @PreAuthorize("hasAuthority('support_read')")
    @Operation(summary="Get a support conversation",description="Compact account/assignee availability and own capabilities; no CV, application or verification dossier content.")
    public ApiResponse<AdminConversation> detail(@PathVariable String conversationId) { return ApiResponse.success(service.adminDetail(conversationId)); }
    @GetMapping("/conversations/{conversationId}/messages")
    @PreAuthorize("hasAuthority('support_read')")
    @Operation(summary="Get support messages",description="One exclusive beforeSeq/afterSeq cursor, limit 1..100, ASC output. Does not mark read for this or another Admin.")
    public ApiResponse<CursorPage<Message>> messages(@PathVariable String conversationId,@RequestParam(required=false) String beforeSeq,@RequestParam(required=false) String afterSeq,@RequestParam(defaultValue="50") int limit) {
        return ApiResponse.success(service.messages(Mode.ADMIN,conversationId,beforeSeq,afterSeq,limit));
    }
    @PostMapping("/conversations/{conversationId}/messages")
    @PreAuthorize("hasAuthority('support_read') and hasAuthority('support_reply')")
    @Operation(summary="Reply to my assigned support request",description="Requires support_read AND support_reply, current assignment/stateVersion and an eligible requester. A manager must assign to themselves before replying.")
    public ApiResponse<CommandResult<AdminSnapshot,AdminEvent>> send(@PathVariable String conversationId,@Valid @RequestBody Send body) {
        return ApiResponse.success(service.adminCommand(Action.SEND,conversationId,body));
    }
    @PutMapping("/conversations/{conversationId}/read-state")
    @PreAuthorize("hasAuthority('support_read')")
    @Operation(summary="Advance this Admin read cursor",description="Affects only the caller; GREATEST keeps old-tab requests from decreasing the cursor. Only the supplied displayed seq is marked.")
    public ApiResponse<org.backend.support.dto.SupportResponses.ReadState> read(@PathVariable String conversationId,@Valid @RequestBody org.backend.support.dto.SupportRequests.ReadState body) {
        return ApiResponse.success(service.markRead(Mode.ADMIN,conversationId,body));
    }
    @GetMapping("/conversations/{conversationId}/events")
    @PreAuthorize("hasAuthority('support_read')")
    @Operation(summary="Get support assignment/resolution history",description="Immutable lifecycle history using event seq, separately from message seq. Does not expose command receipts or tokens.")
    public ApiResponse<CursorPage<AdminEvent>> events(@PathVariable String conversationId,@RequestParam(required=false) String beforeSeq,@RequestParam(required=false) String afterSeq,@RequestParam(defaultValue="50") int limit) {
        return ApiResponse.success(service.adminEvents(conversationId,beforeSeq,afterSeq,limit));
    }
    @PostMapping("/conversations/{conversationId}/claim")
    @PreAuthorize("hasAuthority('support_read') and hasAuthority('support_reply')")
    @Operation(summary="Claim an open support request",description="Requires support_read AND support_reply. Atomic OPEN to IN_PROGRESS; simultaneous claim has one winner.")
    public ApiResponse<CommandResult<AdminSnapshot,AdminEvent>> claim(@PathVariable String conversationId,@Valid @RequestBody Claim body) {
        return ApiResponse.success(service.adminCommand(Action.CLAIM,conversationId,body));
    }
    @PostMapping("/conversations/{conversationId}/release")
    @PreAuthorize("hasAuthority('support_read') and (hasAuthority('support_reply') or hasAuthority('support_manage'))")
    @Operation(summary="Return a request to the open queue",description="Requires support_read AND (support_manage OR assigned support_reply). Mandatory public reason. Ineligible assignees can be released by a manager.")
    public ApiResponse<CommandResult<AdminSnapshot,AdminEvent>> release(@PathVariable String conversationId,@Valid @RequestBody Release body) {
        return ApiResponse.success(service.adminCommand(Action.RELEASE,conversationId,body));
    }
    @PostMapping("/conversations/{conversationId}/assign")
    @PreAuthorize("hasAuthority('support_read') and hasAuthority('support_manage')")
    @Operation(summary="Assign or transfer a support request",description="Requires support_read AND support_manage. Target must be an eligible ADMIN with support_read AND support_reply; recheck on mutation. Same assignee is 409.")
    public ApiResponse<CommandResult<AdminSnapshot,AdminEvent>> assign(@PathVariable String conversationId,@Valid @RequestBody Assign body) {
        return ApiResponse.success(service.adminCommand(Action.ASSIGN,conversationId,body));
    }
    @PostMapping("/conversations/{conversationId}/resolve")
    @PreAuthorize("hasAuthority('support_read') and (hasAuthority('support_reply') or hasAuthority('support_manage'))")
    @Operation(summary="Resolve a support request",description="support_read AND (support_manage for OPEN/IN_PROGRESS OR assigned support_reply for IN_PROGRESS). Requires current stateVersion AND lastMessageSeq, preventing closure over unseen new arrivals.")
    public ApiResponse<CommandResult<AdminSnapshot,AdminEvent>> resolve(@PathVariable String conversationId,@Valid @RequestBody Resolve body) {
        return ApiResponse.success(service.adminCommand(Action.RESOLVE,conversationId,body));
    }
    @GetMapping("/assignees")
    @PreAuthorize("hasAuthority('support_read') and hasAuthority('support_manage')")
    @Operation(summary="List eligible support assignees",description="Requires support_read AND support_manage. Only eligible ADMIN accounts with read+reply, with ID/displayName; no email or role grants. Sort displayName ASC/id ASC.")
    public ApiResponse<PageResponse<AssigneeOption>> assignees(@RequestParam(required=false) String keyword,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.assignees(keyword,page,size));
    }
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('support_read')")
    @Operation(summary="Get support inbox counters",description="Includes OPEN, own IN_PROGRESS, needs reassignment, RESOLVED and unread messages in the shared unassigned queue plus this Admin's assigned requests. Other Admin replies/system events do not increase Admin unread.")
    public ApiResponse<AdminSummary> summary() { return ApiResponse.success(service.adminSummary()); }
}
