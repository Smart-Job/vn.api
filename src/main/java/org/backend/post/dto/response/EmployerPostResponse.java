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
public class EmployerPostResponse {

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
    private Integer minExperience;
    private Integer maxExperience;
    private String experienceLevelCode;
    private LookupValueResponse experienceLevel;
    private Instant startTime;
    private Instant endTime;
    private Integer workingHourPerDay;
    private List<String> workingDayCodes;
    private List<String> workingShiftCodes;
    private List<String> skillCodes;
    private List<LookupValueResponse> skills;
    private List<String> benefitCodes;
    private List<LookupValueResponse> benefits;
    private String jobPositionCode;
    private LookupValueResponse jobPosition;
    private List<String> languageCodes;
    private List<LookupValueResponse> languages;
    private String industryCode;
    private LookupValueResponse industry;
    private List<String> requiredDocumentCodes;
    private List<LookupValueResponse> requiredDocuments;
    private List<String> workConditionCodes;
    private List<LookupValueResponse> workConditions;
    private List<String> workEquipmentCodes;
    private List<LookupValueResponse> workEquipments;
    private boolean featureJob;
    private Integer featureDuration;
    private Instant featureStartTime;
    private boolean urgentHiring;
    private boolean receiveNotifyNewApplication;
    private boolean showContactInformation;
    private boolean autoApproveApplication;
    private Instant activeDate;
    private Instant expireDate;
    private String payrollCycle;
    private PostStatus status;
    private Instant createdAt;
    private Instant lastModifiedAt;

    public static EmployerPostResponse from(
            EmployerPost post,
            LookupValueResponse experienceLevel,
            List<LookupValueResponse> skills,
            List<LookupValueResponse> benefits,
            LookupValueResponse jobPosition,
            List<LookupValueResponse> languages,
            LookupValueResponse industry,
            List<LookupValueResponse> requiredDocuments,
            List<LookupValueResponse> workConditions,
            List<LookupValueResponse> workEquipments) {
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
                .minExperience(post.getMinExperience())
                .maxExperience(post.getMaxExperience())
                .experienceLevelCode(post.getExperienceLevelCode())
                .experienceLevel(experienceLevel)
                .startTime(post.getStartTime())
                .endTime(post.getEndTime())
                .workingHourPerDay(post.getWorkingHourPerDay())
                .workingDayCodes(copy(post.getWorkingDayCodes()))
                .workingShiftCodes(copy(post.getWorkingShiftCodes()))
                .skillCodes(copy(post.getSkillCodes()))
                .skills(skills)
                .benefitCodes(copy(post.getBenefitCodes()))
                .benefits(benefits)
                .jobPositionCode(post.getJobPositionCode())
                .jobPosition(jobPosition)
                .languageCodes(copy(post.getLanguageCodes()))
                .languages(languages)
                .industryCode(post.getIndustryCode())
                .industry(industry)
                .requiredDocumentCodes(copy(post.getRequiredDocumentCodes()))
                .requiredDocuments(requiredDocuments)
                .workConditionCodes(copy(post.getWorkConditionCodes()))
                .workConditions(workConditions)
                .workEquipmentCodes(copy(post.getWorkEquipmentCodes()))
                .workEquipments(workEquipments)
                .featureJob(post.isFeatureJob())
                .featureDuration(post.getFeatureDuration())
                .featureStartTime(post.getFeatureStartTime())
                .urgentHiring(post.isUrgentHiring())
                .receiveNotifyNewApplication(post.isReceiveNotifyNewApplication())
                .showContactInformation(post.isShowContactInformation())
                .autoApproveApplication(post.isAutoApproveApplication())
                .activeDate(post.getActiveDate())
                .expireDate(post.getExpireDate())
                .payrollCycle(post.getPayrollCycle())
                .status(post.getStatus())
                .createdAt(post.getCreatedAt())
                .lastModifiedAt(post.getLastModifiedAt())
                .build();
    }

    private static List<String> copy(List<String> values) {
        return values == null ? List.of() : List.copyOf(values);
    }
}

