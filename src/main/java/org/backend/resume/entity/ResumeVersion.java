package org.backend.resume.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.common.entity.AbstractAuditingEntity;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "resume_versions", uniqueConstraints = @UniqueConstraint(
        name = "uk_resume_versions_number", columnNames = {"resume_id", "version_no"}))
public class ResumeVersion extends AbstractAuditingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "resume_id", nullable = false)
    private Resume resume;

    @Column(name = "version_no", nullable = false)
    private int versionNo;

    @Column(name = "restored_from_version_no")
    private Integer restoredFromVersionNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_revision_id", nullable = false)
    private ResumeTemplateRevision templateRevision;

    @Column(columnDefinition = "TEXT")
    private String html;

    @Column(name = "full_name", length = 100)
    private String fullName;

    @Column(length = 150)
    private String headline;

    @Column(name = "avatar_file_id")
    private Long avatarFileId;

    @Column(length = 100)
    private String email;

    @Column(length = 20)
    private String phone;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "gender_text", length = 50)
    private String genderText;

    @Column(name = "location_text", length = 150)
    private String locationText;

    @Column(name = "address_detail", length = 255)
    private String addressDetail;

    @Column(columnDefinition = "TEXT")
    private String summary;
}
