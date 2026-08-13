package org.backend.notification.email.repository;

import org.backend.notification.email.entity.EmailTemplate;
import org.backend.notification.email.enums.EmailTemplateCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmailTemplateRepository extends JpaRepository<EmailTemplate, Long> {

    boolean existsByCode(EmailTemplateCode code);

    Optional<EmailTemplate> findByCode(EmailTemplateCode code);
}
