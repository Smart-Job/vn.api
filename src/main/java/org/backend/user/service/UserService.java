package org.backend.user.service;

import org.backend.user.entity.User;

import java.util.Optional;

public interface UserService {

    void seedAdminAccount();

    User getCurrentUserLogin();

    /** Như getCurrentUserLogin nhưng trả rỗng khi chưa đăng nhập, cho API công khai. */
    Optional<User> findCurrentUserLogin();
}
