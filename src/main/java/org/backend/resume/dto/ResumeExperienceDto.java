package org.backend.resume.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResumeExperienceDto {

    private Long id;

    private String companyName;

    private String position;

    private String startDate;

    private String endDate;

    private Boolean current;

    private String description;
}
