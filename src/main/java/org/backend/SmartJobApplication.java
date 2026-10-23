package org.backend;

import lombok.RequiredArgsConstructor;
import org.backend.notification.email.service.EmailTemplateService;
import org.backend.permission.PermissionSeedingJob;
import org.backend.role.service.AdminRoleTemplateSeeder;
import org.backend.user.service.UserService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableAsync
@EnableScheduling
@SpringBootApplication
@RequiredArgsConstructor
public class SmartJobApplication implements CommandLineRunner {

    private final PermissionSeedingJob permissionSeedingJob;
    private final EmailTemplateService emailTemplateService;
    private final UserService userService;
    private final AdminRoleTemplateSeeder adminRoleTemplateSeeder;

    public static void main(String[] args) {
        SpringApplication.run(SmartJobApplication.class, args);
    }

    @Override
    public void run(String... args) {
        permissionSeedingJob.seedPermissions();
        adminRoleTemplateSeeder.seedRoles();
        emailTemplateService.seedEmailTemplates();
        userService.seedAdminAccount();
    }
}
