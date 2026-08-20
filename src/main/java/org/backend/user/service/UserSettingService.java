package org.backend.user.service;

import org.backend.user.dto.request.UpdateUserSettingRequest;
import org.backend.user.dto.response.UserSettingResponse;

public interface UserSettingService {

    UserSettingResponse getCurrentUserSetting();

    UserSettingResponse updateCurrentUserSetting(UpdateUserSettingRequest request);
}
