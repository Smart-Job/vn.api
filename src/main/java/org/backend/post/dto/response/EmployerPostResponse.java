package org.backend.post.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.address.dto.response.AddressResponse;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
public class EmployerPostResponse implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long employerId;
    private EmployerPostCompanyResponse company;
    private AddressResponse location;
    private String title;
    private String workType;
    private String jobType;
    private String description;
    private EmployerSalaryResponse salary;
    private Integer positions;
    private Integer recruitmentRound;
    private Integer minExperience;
    private Integer maxExperience;
    private String experienceLevelCode;
    private LookupValueResponse experienceLevel;
    private List<String> skillCodes;
    private List<LookupValueResponse> skills;
    private List<String> benefitCodes;
    private List<LookupValueResponse> benefits;
    private String jobPositionCode;
    private LookupValueResponse jobPosition;
    private boolean receiveNotifyNewApplication;
    private boolean showContactInformation;
    private Instant activeDate;
    private Instant expireDate;
    private PostStatus status;
    /** Hết thời hạn hiển thị của lần đăng hiện tại. */
    private Instant paidUntil;
    /** Gói của công ty khi đăng tin (FREE / VIP / SUPER_VIP) — FE hiện nhãn VIP; tìm kiếm ưu tiên theo {@code listingPriority}. */
    private String planCode;
    private Integer listingPriority;
    /** Nhãn "Nổi bật" khi {@code featuredUntil} còn ở tương lai. */
    private boolean featured;
    private Instant featuredUntil;
    private Instant createdAt;
    private Instant lastModifiedAt;

    public static EmployerPostResponse from(
            EmployerPost post,
            LookupValueResponse experienceLevel,
            List<LookupValueResponse> skills,
            List<LookupValueResponse> benefits,
            LookupValueResponse jobPosition) {
        if (post == null) {
            return null;
        }

        return EmployerPostResponse.builder()
                .id(post.getId())
                .employerId(post.getEmployer() == null ? null : post.getEmployer().getId())
                .company(EmployerPostCompanyResponse.from(post.getCompany()))
                .location(AddressResponse.from(post.getLocation()))
                .title(post.getTitle())
                .workType(post.getWorkType())
                .jobType(post.getJobType())
                .description(post.getDescription())
                .salary(EmployerSalaryResponse.from(post.getSalary()))
                .positions(post.getPositions())
                .recruitmentRound(post.getRecruitmentRound())
                .minExperience(post.getMinExperience())
                .maxExperience(post.getMaxExperience())
                .experienceLevelCode(post.getExperienceLevelCode())
                .experienceLevel(experienceLevel)
                .skillCodes(copy(post.getSkillCodes()))
                .skills(skills)
                .benefitCodes(copy(post.getBenefitCodes()))
                .benefits(benefits)
                .jobPositionCode(post.getJobPositionCode())
                .jobPosition(jobPosition)
                .receiveNotifyNewApplication(post.isReceiveNotifyNewApplication())
                .showContactInformation(post.isShowContactInformation())
                .activeDate(post.getActiveDate())
                .expireDate(post.getExpireDate())
                .status(post.getStatus())
                .paidUntil(post.getPaidUntil())
                .planCode(post.getPlanCode())
                .listingPriority(post.getListingPriority())
                .featured(post.isFeatured(Instant.now()))
                .featuredUntil(post.getFeaturedUntil())
                .createdAt(post.getCreatedAt())
                .lastModifiedAt(post.getLastModifiedAt())
                .build();
    }

    private static List<String> copy(List<String> values) {
        return values == null ? List.of() : List.copyOf(values);
    }
}
