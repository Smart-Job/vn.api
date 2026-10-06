package org.backend.resume.repository;

import org.backend.resume.entity.ResumeTemplateRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ResumeTemplateRevisionRepository extends JpaRepository<ResumeTemplateRevision, Long> {
    Optional<ResumeTemplateRevision> findByIdAndTemplate_ActiveTrue(Long id);
}
