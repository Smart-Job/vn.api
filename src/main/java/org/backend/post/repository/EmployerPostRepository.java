package org.backend.post.repository;

import org.backend.post.entity.EmployerPost;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface EmployerPostRepository extends JpaRepository<EmployerPost, Long>, JpaSpecificationExecutor<EmployerPost> {

    long countByEmployer_Id(Long employerId);

    long countByCompany_Id(Long companyId);

    @Query("""
            SELECT p.status, COUNT(p) FROM EmployerPost p
            WHERE p.employer.id = :employerId
            GROUP BY p.status
            """)
    List<Object[]> countByStatusForEmployer(@Param("employerId") Long employerId);

    @Query("""
            SELECT p.status, COUNT(p) FROM EmployerPost p
            WHERE p.company.id = :companyId
            GROUP BY p.status
            """)
    List<Object[]> countByStatusForCompany(@Param("companyId") Long companyId);
}
