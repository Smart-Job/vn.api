package org.backend.chat;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.backend.chat.ChatModels.*;
import org.backend.common.response.ApiResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/chat/conversations")
@PreAuthorize("hasAnyRole('EMPLOYER','JOB_SEEKER')")
@ConditionalOnProperty(prefix="app.chat",name="enabled",havingValue="true",matchIfMissing=true)
@Tag(name="[Chat] Recruitment",description="Employer/job seeker messaging after an application. All reads/writes enforce participant ownership; Admin and the AI agent are separate. WebSocket /ws/chat uses AUTH as its first frame; see docs/recruitment-chat-fe.md.")
public class ChatController {
    private final ChatService service;

    public ChatController(ChatService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary="Open or reuse a recruitment conversation",
            description="Body applicationId must belong to the authenticated candidate or the post owner. Reuses one conversation per employer/candidate pair across posts and recruitment rounds. Invalid or foreign application returns 404. Does not send a message.")
    public ResponseEntity<ApiResponse<Conversation>> open(@RequestBody OpenRequest request) { return response(service.open(request)); }

    @GetMapping
    @Operation(summary="List my conversations and unread totals",
            description="page>=0, size=1..100 (default 20). Each item includes peerOnline, last message, read cursors and unreadCount. unreadMessages/unreadConversations are totals across the whole inbox, independent of pagination.")
    public ResponseEntity<ApiResponse<Inbox>> inbox(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return response(service.inbox(page,size));
    }

    @GetMapping("/{id}/messages")
    @Operation(summary="Read saved messages using a sequence cursor",
            description="Without cursor returns the latest messages, ordered oldest to newest. beforeSequence>0 loads older messages; afterSequence>=0 catches up after reconnect. Do not combine cursors. size=1..100, default 50; hasMore indicates another page in the requested direction. Reading history does not mark it read.")
    public ResponseEntity<ApiResponse<MessagePage>> messages(@PathVariable long id,
            @RequestParam(required=false) Long beforeSequence,@RequestParam(required=false) Long afterSequence,
            @RequestParam(defaultValue="50") int size) { return response(service.messages(id,beforeSequence,afterSequence,size)); }

    @PostMapping("/{id}/messages")
    @Operation(summary="Send a text message and notify both participants after commit",
            description="content=1..4000 characters; clientMessageId is a required UUID generated once per send and reused on retries. Same key/content returns the stored message; different content with that key returns 409. Sender is inferred from the access token. Foreign conversation returns 404.")
    public ResponseEntity<ApiResponse<Message>> send(@PathVariable long id,@RequestBody SendRequest request) { return response(service.send(id,request)); }

    @PatchMapping("/{id}/read")
    @Operation(summary="Mark messages through a sequence as read",
            description="Send throughSequence of the last message actually displayed, from 0 to lastSequence. Read cursors only advance; concurrent unread messages beyond that cursor remain unread. Publishes conversation.read to both participants after commit.")
    public ResponseEntity<ApiResponse<ReadReceipt>> read(@PathVariable long id,@RequestBody ReadRequest request) { return response(service.read(id,request)); }

    private <T> ResponseEntity<ApiResponse<T>> response(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(value));
    }
}
