package org.backend.resume.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResumeLanguageDto {

    private Long id;

    private String languageName;

    private String proficiencyText;

    private String certificateName;

    private String score;
}
