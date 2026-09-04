package org.backend.company.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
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
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.user.entity.User;

import java.time.Instant;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "company_verification_request_histories")
public class CompanyVerificationHistory extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "verification_request_id", nullable = false)
    private CompanyVerificationRequest verificationRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_user_id", nullable = false)
    private User reviewer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CompanyVerificationRequestStatus action;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_request_status", nullable = false, length = 30)
    private CompanyVerificationRequestStatus previousRequestStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_request_status", nullable = false, length = 30)
    private CompanyVerificationRequestStatus newRequestStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_company_status", nullable = false, length = 30)
    private CompanyVerificationStatus previousCompanyStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_company_status", nullable = false, length = 30)
    private CompanyVerificationStatus newCompanyStatus;

    @Column(length = 500)
    private String rejectionReason;

    @Column(length = 500)
    private String note;

    @Builder.Default
    @Column(nullable = false)
    private Instant reviewedAt = Instant.now();
}
