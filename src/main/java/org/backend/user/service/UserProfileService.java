package org.backend.user.service;

import org.backend.auth.dto.response.CurrentUserResponse;
import org.backend.user.dto.request.UpdateUserProfileRequest;

public interface UserProfileService {
    CurrentUserResponse getCurrentProfile();

    CurrentUserResponse updateCurrentProfile(UpdateUserProfileRequest request);
}
