package org.backend.user.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.user.dto.request.UpdateUserSettingRequest;
import org.backend.user.dto.response.UserSettingResponse;
import org.backend.user.entity.User;
import org.backend.user.entity.UserSetting;
import org.backend.user.repository.UserRepository;
import org.backend.user.repository.UserSettingRepository;
import org.backend.user.service.UserSettingService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserSettingServiceImpl implements UserSettingService {

    private final UserRepository userRepository;
    private final UserSettingRepository userSettingRepository;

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
        User user = getRequiredCurrentUser();
        return userSettingRepository.findByUserId(user.getId())
                .orElseGet(() -> userSettingRepository.save(UserSetting.builder()
                        .user(user)
                        .build()));
    }

    private User getRequiredCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUserPrincipal principal)) {
            throw new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED);
        }

        return userRepository.findById(principal.id())
                .orElseThrow(() -> new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED));
    }
}



