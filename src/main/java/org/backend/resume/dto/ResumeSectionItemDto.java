package org.backend.resume.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResumeSectionItemDto {

    private Long id;

    private String title;

    private String subtitle;

    private String startDate;

    private String endDate;

    private String url;

    private String description;
}
