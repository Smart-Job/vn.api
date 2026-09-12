package org.backend.post.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.address.dto.request.AddressRequest;
import org.backend.post.enums.PostStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EmployerPostRequest {

    @NotBlank(message = "EMPLOYER_POST_VALID_TITLE_REQUIRED")
    @Size(max = 200, message = "EMPLOYER_POST_VALID_TITLE_MAX_200")
    private String title;

    @Size(max = 50, message = "EMPLOYER_POST_VALID_WORK_TYPE_MAX_50")
    private String workType;

    @Size(max = 50, message = "EMPLOYER_POST_VALID_JOB_TYPE_MAX_50")
    private String jobType;

    @NotBlank(message = "EMPLOYER_POST_VALID_DESCRIPTION_REQUIRED")
    @Size(max = 10000, message = "EMPLOYER_POST_VALID_DESCRIPTION_MAX_10000")
    private String description;

    @Valid
    @NotNull(message = "EMPLOYER_POST_VALID_SALARY_REQUIRED")
    private EmployerSalaryRequest salary;

    @NotNull(message = "EMPLOYER_POST_VALID_POSITIONS_REQUIRED")
    @Min(value = 1, message = "EMPLOYER_POST_VALID_POSITIONS_MIN_1")
    private Integer positions;

    @Min(value = 0, message = "EMPLOYER_POST_VALID_MIN_EXPERIENCE_INVALID")
    private Integer minExperience;

    @Min(value = 0, message = "EMPLOYER_POST_VALID_MAX_EXPERIENCE_INVALID")
    private Integer maxExperience;

    @Size(max = 50, message = "EMPLOYER_POST_VALID_EXPERIENCE_LEVEL_MAX_50")
    private String experienceLevelCode;

    private Instant startTime;

    private Instant endTime;

    @Min(value = 1, message = "EMPLOYER_POST_VALID_WORKING_HOUR_MIN_1")
    private Integer workingHourPerDay;

    private List<@Size(max = 30, message = "EMPLOYER_POST_VALID_WORKING_DAY_MAX_30") String> workingDayCodes = new ArrayList<>();

    private List<@Size(max = 30, message = "EMPLOYER_POST_VALID_WORKING_SHIFT_MAX_30") String> workingShiftCodes = new ArrayList<>();

    private List<@Size(max = 50, message = "EMPLOYER_POST_VALID_LOOKUP_CODE_MAX_50") String> skillCodes = new ArrayList<>();

    private List<@Size(max = 50, message = "EMPLOYER_POST_VALID_LOOKUP_CODE_MAX_50") String> benefitCodes = new ArrayList<>();

    @Size(max = 50, message = "EMPLOYER_POST_VALID_LOOKUP_CODE_MAX_50")
    private String jobPositionCode;

    private List<@Size(max = 50, message = "EMPLOYER_POST_VALID_LOOKUP_CODE_MAX_50") String> languageCodes = new ArrayList<>();

    @Size(max = 50, message = "EMPLOYER_POST_VALID_LOOKUP_CODE_MAX_50")
    private String industryCode;

    private List<@Size(max = 50, message = "EMPLOYER_POST_VALID_LOOKUP_CODE_MAX_50") String> requiredDocumentCodes = new ArrayList<>();

    private List<@Size(max = 50, message = "EMPLOYER_POST_VALID_LOOKUP_CODE_MAX_50") String> workConditionCodes = new ArrayList<>();

    private List<@Size(max = 50, message = "EMPLOYER_POST_VALID_LOOKUP_CODE_MAX_50") String> workEquipmentCodes = new ArrayList<>();

    @JsonAlias("isFeatureJob")
    private boolean featureJob = false;

    @Min(value = 1, message = "EMPLOYER_POST_VALID_FEATURE_DURATION_MIN_1")
    private Integer featureDuration;

    private boolean urgentHiring = false;

    private boolean receiveNotifyNewApplication = false;

    private boolean showContactInformation = false;

    private boolean autoApproveApplication = false;

    private Instant expireDate;

    @Size(max = 50, message = "EMPLOYER_POST_VALID_PAYROLL_CYCLE_MAX_50")
    private String payrollCycle;

    @Valid
    private AddressRequest location;

    private PostStatus status;
}


