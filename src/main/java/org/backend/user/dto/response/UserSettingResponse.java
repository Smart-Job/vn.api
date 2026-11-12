package org.backend.user.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.user.entity.User;
import org.backend.user.enums.Language;

@Getter
@Builder
public class UserSettingResponse {

    private Long id;
    private Long userId;
    private Language language;

    public static UserSettingResponse from(User user) {
        return UserSettingResponse.builder()
                .id(user.getSettingId() == null ? user.getId() : user.getSettingId())
                .userId(user.getId())
                .language(user.getLanguage())
                .build();
    }
}
