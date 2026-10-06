package org.backend.resume.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResumeProjectDto {

    private Long id;

    private String name;

    private String role;

    private String url;

    private String startDate;

    private String endDate;

    private Boolean current;

    private String description;
}
