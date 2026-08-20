package org.backend.user.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.user.entity.UserSetting;
import org.backend.user.enums.Language;

@Getter
@Builder
public class UserSettingResponse {

    private Long id;
    private Long userId;
    private Language language;

    public static UserSettingResponse from(UserSetting setting) {
        return UserSettingResponse.builder()
                .id(setting.getId())
                .userId(setting.getUser().getId())
                .language(setting.getLanguage())
                .build();
    }
}
