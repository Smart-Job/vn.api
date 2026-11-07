package org.backend.post.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.post.entity.RecruitmentRound;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;

import java.time.Instant;

@Getter
@Builder
public class RecruitmentRoundResponse {
    private int number;
    private Instant openedAt;
    private Instant closedAt;
    private String closeReason;
    private int positions;
    private boolean legacy;
    private boolean current;

    public static RecruitmentRoundResponse from(RecruitmentRound round, EmployerPost post, Instant now) {
        boolean current = round.getNumber().equals(post.getRecruitmentRound());
        Instant closedAt = round.getClosedAt();
        String reason = round.getCloseReason();
        if (current && closedAt == null && post.getStatus() == PostStatus.ACTIVE) {
            Instant expires = post.getExpireDate();
            Instant paidUntil = post.getPaidUntil();
            if (expires != null && !expires.isAfter(now)) {
                closedAt = expires;
                reason = "EXPIRED";
            }
            if (paidUntil != null && !paidUntil.isAfter(now)
                    && (closedAt == null || paidUntil.isBefore(closedAt))) {
                closedAt = paidUntil;
                reason = "EXPIRED";
            }
        }
        return RecruitmentRoundResponse.builder().number(round.getNumber())
                .openedAt(round.getOpenedAt()).closedAt(closedAt).closeReason(reason)
                .positions(round.getPositions()).legacy(round.isLegacy()).current(current).build();
    }
}
