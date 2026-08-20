package org.backend.user.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.backend.user.enums.Language;

@Getter
@Setter
public class UpdateUserSettingRequest {

    @NotNull(message = "USER_SETTING_VALID_LANGUAGE_REQUIRED")
    private Language language;
}

