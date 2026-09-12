package org.backend.post.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.address.entity.Address;
import org.backend.common.entity.SoftDeleteEntity;
import org.backend.common.persistence.StringListJsonConverter;
import org.backend.company.entity.Company;
import org.backend.post.enums.PostStatus;
import org.backend.user.entity.User;
import org.hibernate.annotations.NotFound;
import org.hibernate.annotations.NotFoundAction;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "employer_posts")
public class EmployerPost extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employer_id", nullable = false)
    private User employer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @OneToOne
    @NotFound(action = NotFoundAction.IGNORE)
    @JoinColumn(name = "location_id")
    private Address location;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "work_type", length = 50)
    private String workType;

    @Column(name = "job_type", length = 50)
    private String jobType;

    @Column(columnDefinition = "TEXT")
    private String description;

    @OneToOne(cascade = CascadeType.ALL, orphanRemoval = true)
    @NotFound(action = NotFoundAction.IGNORE)
    @JoinColumn(name = "salary_id")
    private EmployerPostSalary salary;

    private Integer positions;

    @Column(name = "min_experience")
    private Integer minExperience;

    @Column(name = "max_experience")
    private Integer maxExperience;

    @Column(name = "experience_level_code", length = 50)
    private String experienceLevelCode;

    @Column(name = "start_time")
    private Instant startTime;

    @Column(name = "end_time")
    private Instant endTime;

    @Column(name = "working_hour_per_day")
    private Integer workingHourPerDay;

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "working_day_codes", columnDefinition = "TEXT", nullable = false)
    private List<String> workingDayCodes = new ArrayList<>();

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "working_shift_codes", columnDefinition = "TEXT", nullable = false)
    private List<String> workingShiftCodes = new ArrayList<>();

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "skill_codes", columnDefinition = "TEXT", nullable = false)
    private List<String> skillCodes = new ArrayList<>();

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "benefit_codes", columnDefinition = "TEXT", nullable = false)
    private List<String> benefitCodes = new ArrayList<>();

    @Column(name = "job_position_code", length = 50)
    private String jobPositionCode;

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "language_codes", columnDefinition = "TEXT", nullable = false)
    private List<String> languageCodes = new ArrayList<>();

    @Column(name = "industry_code", length = 50)
    private String industryCode;

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "required_document_codes", columnDefinition = "TEXT", nullable = false)
    private List<String> requiredDocumentCodes = new ArrayList<>();

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "work_condition_codes", columnDefinition = "TEXT", nullable = false)
    private List<String> workConditionCodes = new ArrayList<>();

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "work_equipment_codes", columnDefinition = "TEXT", nullable = false)
    private List<String> workEquipmentCodes = new ArrayList<>();

    @Builder.Default
    @Column(name = "is_feature_job", nullable = false)
    private boolean featureJob = false;

    @Column(name = "feature_duration")
    private Integer featureDuration;

    @Column(name = "feature_start_time")
    private Instant featureStartTime;

    @Builder.Default
    @Column(name = "urgent_hiring", nullable = false)
    private boolean urgentHiring = false;

    @Builder.Default
    @Column(name = "receive_notify_new_application", nullable = false)
    private boolean receiveNotifyNewApplication = false;

    @Builder.Default
    @Column(name = "show_contact_information", nullable = false)
    private boolean showContactInformation = false;

    @Builder.Default
    @Column(name = "auto_approve_application", nullable = false)
    private boolean autoApproveApplication = false;

    @Column(name = "active_date")
    private Instant activeDate;

    @Column(name = "expire_date")
    private Instant expireDate;

    @Column(name = "payroll_cycle", length = 50)
    private String payrollCycle;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PostStatus status = PostStatus.DRAFT;
}


