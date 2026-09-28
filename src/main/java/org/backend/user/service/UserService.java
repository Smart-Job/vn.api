package org.backend.user.service;

import org.backend.user.entity.User;

public interface UserService {

    void seedAdminAccount();

    User getCurrentUserLogin();
}
