package org.backend.user.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.user.dto.request.UpdateUserSettingRequest;
import org.backend.user.dto.response.UserSettingResponse;
import org.backend.user.entity.User;
import org.backend.user.entity.UserSetting;
import org.backend.user.repository.UserSettingRepository;
import org.backend.user.service.UserSettingService;
import org.backend.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserSettingServiceImpl implements UserSettingService {

    private final UserSettingRepository userSettingRepository;
    private final UserService userService;

    @Override
    @Transactional
    public UserSettingResponse getCurrentUserSetting() {
        return UserSettingResponse.from(getOrCreateCurrentUserSetting());
    }

    @Override
    @Transactional
    public UserSettingResponse updateCurrentUserSetting(UpdateUserSettingRequest request) {
        UserSetting setting = getOrCreateCurrentUserSetting();
        setting.setLanguage(request.getLanguage());
        return UserSettingResponse.from(userSettingRepository.save(setting));
    }

    private UserSetting getOrCreateCurrentUserSetting() {
        User user = userService.getCurrentUserLogin();
        return userSettingRepository.findByUserId(user.getId())
                .orElseGet(() -> userSettingRepository.save(UserSetting.builder()
                        .user(user)
                        .build()));
    }
}



