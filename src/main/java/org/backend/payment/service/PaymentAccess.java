package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.UnauthorizedException;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.repository.CompanyRepository;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.service.UserService;
import org.springframework.stereotype.Component;

/** NTD hiện tại và công ty của họ; mọi API thanh toán phía NTD đi qua đây. */
@Component
@RequiredArgsConstructor
public class PaymentAccess {
    private final UserService userService;
    private final CompanyRepository companyRepository;

    public record Actor(User user, Company company) {
        public Long companyId() {
            return company.getId();
        }
    }

    /** Xem ví/lịch sử: chỉ cần có công ty. */
    public Actor currentEmployer() {
        User user = userService.getCurrentUserLogin();
        if (user.getRole() != UserRole.EMPLOYER) {
            throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_EMPLOYER_ACCOUNT);
        }
        Company company = companyRepository.findByOwnerId(user.getId())
                .orElseThrow(() -> new BadRequestException(ErrorMessage.PAYMENT_COMPANY_REQUIRED));
        return new Actor(user, company);
    }

    /** Mua/tiêu: công ty phải đã xác minh. */
    public Actor currentVerifiedEmployer() {
        Actor actor = currentEmployer();
        if (actor.company().getVerificationStatus() != CompanyVerificationStatus.VERIFIED) {
            throw new BadRequestException(ErrorMessage.PAYMENT_COMPANY_NOT_VERIFIED);
        }
        return actor;
    }
}
