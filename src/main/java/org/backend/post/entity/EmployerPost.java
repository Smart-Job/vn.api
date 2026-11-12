package org.backend.post.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Embedded;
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
import org.backend.company.enums.CompanyVerificationStatus;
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
@org.hibernate.annotations.DynamicUpdate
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

    @Embedded
    private EmployerPostSalary salary;

    @Column(name = "salary_is_deleted", nullable = false)
    private boolean salaryDeleted;

    public EmployerPostSalary getSalary() {
        return salaryDeleted ? null : salary;
    }

    public void setSalary(EmployerPostSalary salary) {
        this.salary = salary;
        this.salaryDeleted = false;
        if (salary != null && salary.getId() == null && id != null) {
            salary.setId(id);
        }
    }

    private Integer positions;

    @Builder.Default
    @Column(name = "recruitment_round", nullable = false)
    private Integer recruitmentRound = 0;

    @Column(name = "min_experience")
    private Integer minExperience;

    @Column(name = "max_experience")
    private Integer maxExperience;

    @Column(name = "experience_level_code", length = 50)
    private String experienceLevelCode;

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
    @Column(name = "receive_notify_new_application", nullable = false)
    private boolean receiveNotifyNewApplication = false;

    @Builder.Default
    @Column(name = "show_contact_information", nullable = false)
    private boolean showContactInformation = false;

    @Column(name = "active_date")
    private Instant activeDate;

    @Column(name = "expire_date")
    private Instant expireDate;

    /**
     * Hết thời gian đăng đã trả. Chỉ module thanh toán ghi (UPDATE trực tiếp) để lưu entity ở các luồng khác không
     * ghi đè giá trị mới hơn.
     */
    @Column(name = "paid_until", insertable = false, updatable = false)
    private Instant paidUntil;

    /** Hết nổi bật; như {@link #paidUntil}, chỉ module thanh toán ghi. */
    @Column(name = "featured_until", insertable = false, updatable = false)
    private Instant featuredUntil;

    /** Ưu tiên trong tìm kiếm theo gói lúc đăng (Miễn phí 0, VIP 1, Siêu VIP 2); chỉ module thanh toán ghi. */
    @Column(name = "listing_priority", insertable = false, updatable = false)
    private Integer listingPriority;

    /** Gói của công ty lúc đăng tin — FE hiện nhãn VIP theo mã này. */
    @Column(name = "plan_code", insertable = false, updatable = false, length = 30)
    private String planCode;

    /** Đã gửi email "tin sắp hết hạn" cho lần đăng hiện tại; chỉ module thanh toán ghi. */
    @Column(name = "expiring_notified_at", insertable = false, updatable = false)
    private Instant expiringNotifiedAt;

    /** Đã gửi email "hết nổi bật"; chỉ module thanh toán ghi. */
    @Column(name = "featured_ended_notified_at", insertable = false, updatable = false)
    private Instant featuredEndedNotifiedAt;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PostStatus status = PostStatus.DRAFT;

    public boolean isPubliclyVisible(Instant now) {
        return status != PostStatus.DRAFT
                && (activeDate == null || !activeDate.isAfter(now))
                && company != null && company.getVerificationStatus() == CompanyVerificationStatus.VERIFIED;
    }

    public boolean isFeatured(Instant now) {
        return featuredUntil != null && featuredUntil.isAfter(now);
    }

    public boolean isOpenForApplications(Instant now) {
        return isPubliclyVisible(now) && status == PostStatus.ACTIVE
                && (expireDate == null || expireDate.isAfter(now));
    }
}
