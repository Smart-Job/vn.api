package org.backend.interview.repository;

import org.backend.interview.entity.InterviewCallEvent;
import org.backend.interview.enums.CallEventType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InterviewCallEventRepository extends JpaRepository<InterviewCallEvent, Long> {

    List<InterviewCallEvent> findByInterviewIdOrderByOccurredAtAscIdAsc(Long interviewId);

    boolean existsBySessionIdAndType(String sessionId, CallEventType type);

    Optional<InterviewCallEvent> findFirstByRoomId(String roomId);

    /** Sự kiện vào / rời gần nhất của một người trong phiên, để bỏ qua webhook trùng. */
    Optional<InterviewCallEvent> findFirstBySessionIdAndParticipantUserIdAndTypeInOrderByOccurredAtDescIdDesc(
            String sessionId, Long participantUserId, Collection<CallEventType> types);

    @Query("SELECT DISTINCT e.roomId FROM InterviewCallEvent e WHERE e.interviewId = :interviewId")
    List<String> findRoomIds(@Param("interviewId") Long interviewId);
}
