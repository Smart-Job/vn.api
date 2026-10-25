package org.backend.company.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.common.entity.SoftDeleteEntity;
import org.backend.company.enums.CompanyVerificationRequestStatus;

import java.time.Instant;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "company_verification_requests")
public class CompanyVerificationRequest extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(name = "business_registration_document_file_id")
    private Long businessRegistrationDocumentFileId;

    @Column(nullable = false, length = 500)
    private String businessRegistrationDocumentUrl;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CompanyVerificationRequestStatus status = CompanyVerificationRequestStatus.PENDING;

    @Builder.Default
    @Column(nullable = false)
    private Instant submittedAt = Instant.now();

    private Instant reviewedAt;

    @Column(length = 500)
    private String rejectionReason;

}
