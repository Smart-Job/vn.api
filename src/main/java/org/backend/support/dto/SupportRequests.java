package org.backend.support.dto;

import jakarta.validation.constraints.NotNull;
import org.backend.support.exception.SupportException;
import org.backend.support.model.SupportTypes.Category;
import java.util.UUID;
import static org.backend.support.dto.SupportInput.*;

public final class SupportRequests {
    private SupportRequests() { }
    public sealed interface Command permits Create, Send, Reopen, Claim, Release, Assign, Resolve {
        UUID commandId();
        default Long expectedStateVersion() { return null; }
    }
    public record Create(@NotNull UUID commandId, String subject, @NotNull Category category, String content) implements Command {
        public Create {
            commandId = command(commandId); subject = text(subject,120,"subject"); content = text(content,2000,"content");
            if (category == null) throw SupportException.badInput("category là bắt buộc");
        }
    }
    public record Send(@NotNull UUID commandId, Long expectedStateVersion, String content) implements Command {
        public Send { commandId=command(commandId); expectedStateVersion=version(expectedStateVersion); content=text(content,2000,"content"); }
    }
    public record Reopen(@NotNull UUID commandId, Long expectedStateVersion, String content) implements Command {
        public Reopen { commandId=command(commandId); expectedStateVersion=version(expectedStateVersion); content=text(content,2000,"content"); }
    }
    public record Claim(@NotNull UUID commandId, Long expectedStateVersion) implements Command {
        public Claim { commandId=command(commandId); expectedStateVersion=version(expectedStateVersion); }
    }
    public record Release(@NotNull UUID commandId, Long expectedStateVersion, String reason) implements Command {
        public Release { commandId=command(commandId); expectedStateVersion=version(expectedStateVersion); reason=text(reason,500,"reason"); }
    }
    public record Assign(@NotNull UUID commandId, Long expectedStateVersion, String assignedAdminId, String reason) implements Command {
        public Assign {
            commandId=command(commandId); expectedStateVersion=version(expectedStateVersion);
            number(assignedAdminId,false,"assignedAdminId"); reason=text(reason,500,"reason");
        }
    }
    public record Resolve(@NotNull UUID commandId, Long expectedStateVersion, String expectedLastMessageSeq, String resolutionSummary) implements Command {
        public Resolve {
            commandId=command(commandId); expectedStateVersion=version(expectedStateVersion);
            number(expectedLastMessageSeq,true,"expectedLastMessageSeq"); resolutionSummary=text(resolutionSummary,500,"resolutionSummary");
        }
    }
    public record ReadState(String lastReadMessageSeq) {
        public ReadState { number(lastReadMessageSeq,true,"lastReadMessageSeq"); }
    }
}
