package org.backend.user.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import java.time.LocalDate;

@Getter
public class UpdateUserProfileRequest {

    @Size(max = 100, message = "USER_VALID_FULL_NAME_MAX_100")
    private String fullName;

    @Pattern(regexp = "^\\+?[0-9]{9,15}$", message = "USER_VALID_PHONE_INVALID")
    private String phone;

    private LocalDate dateOfBirth;

    @Positive(message = "USER_AVATAR_INVALID")
    private Long avatarFileId;

    @JsonIgnore private boolean fullNameProvided;
    @JsonIgnore private boolean phoneProvided;
    @JsonIgnore private boolean dateOfBirthProvided;
    @JsonIgnore private boolean avatarFileIdProvided;

    @JsonSetter("fullName")
    public void setFullName(String fullName) {
        this.fullName = fullName;
        this.fullNameProvided = true;
    }

    @JsonSetter("phone")
    public void setPhone(String phone) {
        this.phone = phone;
        this.phoneProvided = true;
    }

    @JsonSetter("dateOfBirth")
    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
        this.dateOfBirthProvided = true;
    }

    @JsonSetter("avatarFileId")
    public void setAvatarFileId(Long avatarFileId) {
        this.avatarFileId = avatarFileId;
        this.avatarFileIdProvided = true;
    }
}
