package org.backend.user.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.auth.dto.response.CurrentUserResponse;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.file.repository.CommonFileRepository;
import org.backend.user.dto.request.UpdateUserProfileRequest;
import org.backend.user.entity.User;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.UserProfileService;
import org.backend.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class UserProfileServiceImpl implements UserProfileService {

    private final UserService userService;
    private final UserRepository userRepository;
    private final CommonFileRepository fileRepository;

    @Override
    @Transactional(readOnly = true)
    public CurrentUserResponse getCurrentProfile() {
        return CurrentUserResponse.from(userService.getCurrentUserLogin());
    }

    @Override
    @Transactional
    public CurrentUserResponse updateCurrentProfile(UpdateUserProfileRequest request) {
        User user = userService.getCurrentUserLogin();

        if (request.isFullNameProvided()) {
            String fullName = request.getFullName() == null ? null : request.getFullName().trim();
            if (fullName == null || fullName.isEmpty()) {
                throw new BadRequestException(ErrorMessage.USER_FULL_NAME_REQUIRED);
            }
            if (fullName.length() > 100) {
                throw new BadRequestException("USER_VALID_FULL_NAME_MAX_100");
            }
            user.setFullName(fullName);
        }
        if (request.isPhoneProvided()) {
            user.setPhone(request.getPhone());
        }
        if (request.isDateOfBirthProvided()) {
            LocalDate dateOfBirth = request.getDateOfBirth();
            if (dateOfBirth != null && dateOfBirth.isAfter(LocalDate.now())) {
                throw new BadRequestException(ErrorMessage.USER_DATE_OF_BIRTH_INVALID);
            }
            user.setDateOfBirth(dateOfBirth);
        }
        if (request.isAvatarFileIdProvided()) {
            Long avatarFileId = request.getAvatarFileId();
            if (avatarFileId != null) {
                CommonFile file = fileRepository.findById(avatarFileId)
                        .orElseThrow(() -> new BadRequestException(ErrorMessage.USER_AVATAR_INVALID));
                if (file.getType() != FileType.AVATAR || !user.getId().equals(file.getOwnerUserId())) {
                    throw new BadRequestException(ErrorMessage.USER_AVATAR_INVALID);
                }
            }
            user.setAvatarFileId(avatarFileId);
        }

        return CurrentUserResponse.from(userRepository.save(user));
    }
}
