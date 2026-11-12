package org.backend.user.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.user.dto.request.UpdateUserSettingRequest;
import org.backend.user.dto.response.UserSettingResponse;
import org.backend.user.entity.User;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserSettingService;
import org.backend.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserSettingServiceImpl implements UserSettingService {

    private final UserRepository userRepository;
    private final UserService userService;

    @Override
    @Transactional
    public UserSettingResponse getCurrentUserSetting() {
        return UserSettingResponse.from(userService.getCurrentUserLogin());
    }

    @Override
    @Transactional
    public UserSettingResponse updateCurrentUserSetting(UpdateUserSettingRequest request) {
        User user = userService.getCurrentUserLogin();
        user.setLanguage(request.getLanguage());
        return UserSettingResponse.from(userRepository.save(user));
    }
}



