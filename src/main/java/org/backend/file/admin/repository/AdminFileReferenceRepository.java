package org.backend.file.admin.repository;

import org.backend.file.entity.CommonFile;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AdminFileReferenceRepository extends Repository<CommonFile, Long> {

    @Query("""
            SELECT CASE WHEN COUNT(request) > 0 THEN TRUE ELSE FALSE END
            FROM CompanyVerificationRequest request
            JOIN request.company company
            WHERE request.businessRegistrationDocumentFileId = :fileId
              AND company.owner.id = :ownerId
            """)
    boolean isCompanyVerificationDocument(@Param("fileId") Long fileId, @Param("ownerId") Long ownerId);

    @Query("""
            SELECT CASE WHEN COUNT(resume) > 0 THEN TRUE ELSE FALSE END
            FROM Resume resume
            WHERE resume.avatarFileId = :fileId
              AND resume.user.id = :ownerId
            """)
    boolean isResumeAvatar(@Param("fileId") Long fileId, @Param("ownerId") Long ownerId);

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM applications application
                JOIN users candidate ON candidate.id = application.candidate_id AND NOT candidate.is_deleted
                JOIN employer_posts post ON post.id = application.post_id AND NOT post.is_deleted
                WHERE NOT application.is_deleted
                  AND application.candidate_id = :ownerId
                  AND application.resume_snapshot #>> '{profile,avatarFileId}' = CAST(:fileId AS TEXT)
            )
            """, nativeQuery = true)
    boolean isApplicationSnapshotAvatar(@Param("fileId") Long fileId, @Param("ownerId") Long ownerId);
}
