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


}
