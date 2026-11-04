package org.backend.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.file.repository.CommonFileRepository;
import org.backend.user.dto.request.UpdateUserProfileRequest;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.service.impl.UserProfileServiceImpl;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserProfileServiceTest {
    private final UserService userService = mock(UserService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final CommonFileRepository files = mock(CommonFileRepository.class);
    private final UserProfileServiceImpl service = new UserProfileServiceImpl(userService, users, files);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

    @Test
    void patchChangesOnlySuppliedFieldsAndCanClearOptionalFields() throws Exception {
        User user = user();
        user.setPhone("0912345678");
        user.setDateOfBirth(LocalDate.of(1998, 5, 20));
        user.setAvatarFileId(3L);
        when(userService.getCurrentUserLogin()).thenReturn(user);
        when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateUserProfileRequest request = json.readValue("""
                {"fullName":"  New Name  ","phone":null,"avatarFileId":null}
                """, UpdateUserProfileRequest.class);
        var response = service.updateCurrentProfile(request);

        assertEquals("New Name", response.getFullName());
        assertNull(response.getPhone());
        assertNull(response.getAvatarFileId());
        assertEquals(LocalDate.of(1998, 5, 20), response.getDateOfBirth());
        verify(files, never()).findById(any());
    }

    @Test
    void avatarMustBeOwnedByCurrentUserAndHaveAvatarType() throws Exception {
        User user = user();
        when(userService.getCurrentUserLogin()).thenReturn(user);
        UpdateUserProfileRequest request = json.readValue("{\"avatarFileId\":12}", UpdateUserProfileRequest.class);

        when(files.findById(12L)).thenReturn(Optional.of(CommonFile.builder()
                .id(12L).type(FileType.AVATAR).ownerUserId(99L).build()));
        BadRequestException otherUser = assertThrows(BadRequestException.class,
                () -> service.updateCurrentProfile(request));
        assertEquals(ErrorMessage.USER_AVATAR_INVALID, otherUser.getErrorMessage());

        when(files.findById(12L)).thenReturn(Optional.of(CommonFile.builder()
                .id(12L).type(FileType.RESUME_AVATAR).ownerUserId(1L).build()));
        BadRequestException wrongType = assertThrows(BadRequestException.class,
                () -> service.updateCurrentProfile(request));
        assertEquals(ErrorMessage.USER_AVATAR_INVALID, wrongType.getErrorMessage());
        verify(users, never()).save(any());
    }

    @Test
    void validAvatarIsSavedAndFutureBirthDateIsRejected() throws Exception {
        User user = user();
        when(userService.getCurrentUserLogin()).thenReturn(user);
        when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(files.findById(12L)).thenReturn(Optional.of(CommonFile.builder()
                .id(12L).type(FileType.AVATAR).ownerUserId(1L).build()));

        UpdateUserProfileRequest avatar = json.readValue("{\"avatarFileId\":12}", UpdateUserProfileRequest.class);
        assertEquals(12L, service.updateCurrentProfile(avatar).getAvatarFileId());

        UpdateUserProfileRequest futureDate = new UpdateUserProfileRequest();
        futureDate.setDateOfBirth(LocalDate.now().plusDays(1));
        BadRequestException exception = assertThrows(BadRequestException.class,
                () -> service.updateCurrentProfile(futureDate));
        assertEquals(ErrorMessage.USER_DATE_OF_BIRTH_INVALID, exception.getErrorMessage());
    }

    @Test
    void nullFullNameCannotEraseRequiredName() throws Exception {
        User user = user();
        when(userService.getCurrentUserLogin()).thenReturn(user);
        UpdateUserProfileRequest request = json.readValue("{\"fullName\":null}", UpdateUserProfileRequest.class);
        assertTrue(request.isFullNameProvided());
        BadRequestException exception = assertThrows(BadRequestException.class,
                () -> service.updateCurrentProfile(request));
        assertEquals(ErrorMessage.USER_FULL_NAME_REQUIRED, exception.getErrorMessage());
        verify(users, never()).save(any());
    }

    private User user() {
        return User.builder().id(1L).email("user@example.com").fullName("Old Name")
                .role(UserRole.JOB_SEEKER).build();
    }
}
