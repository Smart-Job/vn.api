package org.backend.interview.repository;

import org.backend.interview.entity.Interview;
import org.backend.interview.enums.InterviewStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InterviewRepository extends JpaRepository<Interview, Long>, JpaSpecificationExecutor<Interview> {

    @Override
    @EntityGraph(attributePaths = {"application", "application.post", "application.post.company",
            "address", "address.province", "address.ward"})
    Page<Interview> findAll(Specification<Interview> specification, Pageable pageable);

    @EntityGraph(attributePaths = {"application", "application.post", "application.post.company", "employer", "candidate"})
    Optional<Interview> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"application", "application.post", "application.post.company", "employer", "candidate"})
    Optional<Interview> findByIdAndEmployer_Id(Long id, Long employerId);

    @EntityGraph(attributePaths = {"application", "application.post", "application.post.company", "employer", "candidate"})
    Optional<Interview> findByIdAndCandidate_Id(Long id, Long candidateId);

    boolean existsByApplication_IdAndStatusIn(Long applicationId, Collection<InterviewStatus> statuses);

    default boolean existsOpenByApplicationId(Long applicationId) {
        return existsByApplication_IdAndStatusIn(applicationId, InterviewStatus.OPEN);
    }

    List<Interview> findByApplication_IdAndStatusIn(Long applicationId, Collection<InterviewStatus> statuses);

    long countByApplication_IdAndStatus(Long applicationId, InterviewStatus status);

    long countByEmployer_IdAndScheduledAtAfterAndStatusIn(Long employerId, Instant after,
                                                          Collection<InterviewStatus> statuses);

    /** IR-58: đơn đã có buổi tạo sau buổi này. */
    boolean existsByApplication_IdAndIdGreaterThan(Long applicationId, Long id);

    /** IR-14: buổi mới nhất của đơn, cùng thứ tự với IR-110. */
    Optional<Interview> findFirstByApplication_IdOrderByCreatedAtDescIdDesc(Long applicationId);

    Optional<Interview> findFirstByApplication_IdAndStatusOrderByCreatedAtDescIdDesc(Long applicationId,
                                                                                 InterviewStatus status);

    List<Interview> findByApplication_IdInOrderByCreatedAtAscIdAsc(Collection<Long> applicationIds);

    Optional<Interview> findByVideosdkRoomId(String roomId);

    @Query("SELECT i.videosdkRoomId FROM Interview i WHERE i.id = :id")
    String findRoomId(@Param("id") Long id);

    /**
     * Buổi đang mở của NTD hoặc ứng viên giao khung [start, end). Tham số null không khớp dòng nào.
     */
    @EntityGraph(attributePaths = {"application", "application.post", "application.post.company"})
    @Query("""
            SELECT i FROM Interview i
            WHERE i.status IN :statuses
              AND (i.employer.id = :employerId OR i.candidate.id = :candidateId)
              AND i.scheduledAt < :end AND i.endsAt > :start
              AND i.id <> :excludeId
            ORDER BY i.scheduledAt, i.id
            """)
    List<Interview> findOverlapping(@Param("statuses") Collection<InterviewStatus> statuses,
                                    @Param("employerId") Long employerId, @Param("candidateId") Long candidateId,
                                    @Param("start") Instant start, @Param("end") Instant end,
                                    @Param("excludeId") Long excludeId);

    @Query("""
            SELECT i.id FROM Interview i
            WHERE i.status IN :statuses AND i.reminderSentAt IS NULL
              AND i.scheduledAt > :now AND i.scheduledAt <= :until
            """)
    List<Long> findReminderDue(@Param("statuses") Collection<InterviewStatus> statuses,
                               @Param("now") Instant now, @Param("until") Instant until);

    /** IR-95: phòng còn mở của buổi đã qua giờ đóng khung vào phòng (ends_at + join-late < now). */
    @Query("""
            SELECT i FROM Interview i
            WHERE i.videosdkRoomId IS NOT NULL AND i.roomClosedAt IS NULL AND i.endsAt < :threshold
            """)
    List<Interview> findExpiredOpenRooms(@Param("threshold") Instant threshold);

    // Các UPDATE dưới đây không qua @Version (nguyên tắc 8).

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE interviews SET reminder_sent_at = :now WHERE id = :id AND reminder_sent_at IS NULL",
            nativeQuery = true)
    int claimReminder(@Param("id") Long id, @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE interviews SET videosdk_room_id = :roomId, room_closed_at = NULL
            WHERE id = :id AND videosdk_room_id IS NULL
            """, nativeQuery = true)
    int attachRoom(@Param("id") Long id, @Param("roomId") String roomId);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE interviews SET room_closed_at = :now
            WHERE videosdk_room_id = :roomId AND room_closed_at IS NULL
            """, nativeQuery = true)
    int markRoomClosed(@Param("roomId") String roomId, @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE interviews SET employer_joined_at = :at WHERE id = :id AND employer_joined_at IS NULL",
            nativeQuery = true)
    int markEmployerJoined(@Param("id") Long id, @Param("at") Instant at);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE interviews SET candidate_joined_at = :at WHERE id = :id AND candidate_joined_at IS NULL",
            nativeQuery = true)
    int markCandidateJoined(@Param("id") Long id, @Param("at") Instant at);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE interviews SET call_started_at = :start WHERE id = :id AND call_started_at IS NULL",
            nativeQuery = true)
    int markCallStarted(@Param("id") Long id, @Param("start") Instant start);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE interviews
            SET call_duration_seconds = call_duration_seconds + :seconds,
                call_ended_at = GREATEST(COALESCE(call_ended_at, :end), :end)
            WHERE id = :id
            """, nativeQuery = true)
    int addSessionDuration(@Param("id") Long id, @Param("seconds") long seconds, @Param("end") Instant end);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE interviews
            SET employer_attended_seconds = :employer, candidate_attended_seconds = :candidate,
                both_attended_seconds = :both
            WHERE id = :id
            """, nativeQuery = true)
    int updateAttendance(@Param("id") Long id, @Param("employer") long employer, @Param("candidate") long candidate,
                         @Param("both") long both);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE interviews
            SET call_duration_seconds = :duration, employer_attended_seconds = :employer,
                candidate_attended_seconds = :candidate, both_attended_seconds = :both, call_synced_at = :now
            WHERE id = :id
            """, nativeQuery = true)
    int updateSyncedStats(@Param("id") Long id, @Param("duration") long duration, @Param("employer") long employer,
                          @Param("candidate") long candidate, @Param("both") long both, @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE interviews
            SET call_started_at = LEAST(COALESCE(call_started_at, :start), :start),
                call_ended_at = GREATEST(COALESCE(call_ended_at, :end), :end)
            WHERE id = :id
            """, nativeQuery = true)
    int updateCallWindow(@Param("id") Long id, @Param("start") Instant start, @Param("end") Instant end);
}
