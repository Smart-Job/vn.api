package org.backend.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.user.dto.request.UpdateUserSettingRequest;
import org.backend.user.dto.response.UserSettingResponse;
import org.backend.user.service.UserSettingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users/me/settings")
@Tag(name = "[User Setting] APIs", description = "Current user settings endpoints")
public class UserSettingController {

    private final UserSettingService userSettingService;

    @Operation(summary = "Get current user settings", description = "Get current authenticated user's settings")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "User settings retrieved successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @GetMapping
    public ResponseEntity<ApiResponse<UserSettingResponse>> getCurrentUserSetting() {
        return ResponseEntity.ok(ApiResponse.success(
                userSettingService.getCurrentUserSetting(),
                "USER_SETTING_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Update current user settings", description = "Update current authenticated user's settings")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "User settings updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid input"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @PatchMapping
    public ResponseEntity<ApiResponse<UserSettingResponse>> updateCurrentUserSetting(
            @Valid @RequestBody UpdateUserSettingRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                userSettingService.updateCurrentUserSetting(request),
                "USER_SETTING_UPDATE_SUCCESS"));
    }
}

