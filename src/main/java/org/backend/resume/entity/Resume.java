package org.backend.resume.entity;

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
import org.backend.resume.enums.ResumeSource;
import org.backend.user.entity.User;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "resumes")
public class Resume extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "resume_source", nullable = false, length = 16)
    private ResumeSource resumeSource = ResumeSource.BUILDER;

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

    /** Uploaded file this resume was imported from (private resume-source file); null for builder resumes. */
    @Column(name = "source_file_id")
    private Long sourceFileId;
}
