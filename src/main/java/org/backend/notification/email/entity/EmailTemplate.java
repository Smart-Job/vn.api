package org.backend.notification.email.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.common.entity.SoftDeleteEntity;
import org.backend.notification.email.enums.EmailTemplateCode;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "email_templates", uniqueConstraints = @UniqueConstraint(name = "uk_email_templates_code", columnNames = "code"))
public class EmailTemplate extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, length = 100)
    private EmailTemplateCode code;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false, length = 255)
    private String titleEn;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String contentEn;

    @Column(columnDefinition = "TEXT")
    private String placeHolders;

    @Column(nullable = false)
    private boolean systemTemplate;

    public String getContentByLanguage(String language) {
        if ("en".equalsIgnoreCase(language)) {
            return contentEn;
        }
        return content;
    }

    public String getTitleByLanguage(String language) {
        if ("en".equalsIgnoreCase(language)) {
            return titleEn;
        }
        return title;
    }
}
