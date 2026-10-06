package org.backend.resume.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResumeCertificateDto {

    private Long id;

    private String name;

    private String issuer;

    private String issuedDate;

    private String expiredDate;

    private String url;
}
