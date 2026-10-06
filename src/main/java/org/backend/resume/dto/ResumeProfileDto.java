package org.backend.resume.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResumeProfileDto {

    private String fullName;

    private String headline;

    private Long avatarFileId;

    private String email;

    private String phone;

    private String dateOfBirth;

    private String genderText;

    private String locationText;

    private String addressDetail;

    private String summary;
}
