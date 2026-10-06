package org.backend.resume.dto;

import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResumeEducationDto {

    private Long id;

    private String schoolName;

    private String major;

    private String degreeName;

    private BigDecimal gpa;

    private BigDecimal gpaScale;

    private String startDate;

    private String endDate;

    private Boolean current;

    private String description;
}
