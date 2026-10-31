package org.backend.support.security;

import org.backend.common.security.CurrentUserPrincipal;
import org.backend.support.config.SupportEnabled;
import org.backend.support.exception.SupportException;
import org.backend.support.model.SupportModels.Account;
import org.backend.support.model.SupportTypes.*;
import org.backend.support.repository.SupportRepository;
import org.backend.user.enums.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import java.util.Map;

@Component
@SupportEnabled
public class SupportAccessPolicy {
    private final SupportRepository repository;
    public SupportAccessPolicy(SupportRepository repository) { this.repository=repository; }

    /** Reload using SQL, not a User entity cached before waiting for a support transaction lock. */
    public Account actor(Mode mode,Action action) {
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        if(authentication==null || !authentication.isAuthenticated() || !(authentication.getPrincipal() instanceof CurrentUserPrincipal p) || p.id()==null || !p.active())
            throw new SupportException(HttpStatus.UNAUTHORIZED,"SUPPORT_AUTH_REQUIRED","Cần đăng nhập bằng access token hợp lệ",Map.of());
        Account actor=repository.account(p.id());
        if(actor==null || !actor.available())
            throw new SupportException(HttpStatus.UNAUTHORIZED,"SUPPORT_ACCOUNT_UNAVAILABLE","Tài khoản không còn đủ điều kiện sử dụng",Map.of());
        if(mode==Mode.REQUESTER) {
            if(!actor.requester()) throw SupportException.forbidden("SUPPORT_REQUESTER_REQUIRED","Chỉ Employer hoặc Jobseeker được mở cuộc hỗ trợ");
        } else {
            if(actor.role()!=UserRole.ADMIN || !actor.has("support_read")) throw SupportException.forbidden("SUPPORT_PERMISSION_REQUIRED","Cần tài khoản Admin và quyền đọc hỗ trợ");
            if(action!=null) switch(action) {
                case SEND,CLAIM -> require(actor.has("support_reply"));
                case ASSIGN -> require(actor.has("support_manage"));
                case RELEASE,RESOLVE -> require(actor.has("support_reply") || actor.has("support_manage"));
                default -> throw SupportException.forbidden("SUPPORT_INVALID_ACTOR","Admin không thực hiện thao tác này");
            }
        }
        return actor;
    }
    public void requireManager(Account actor) { require(actor.has("support_manage")); }
    private static void require(boolean allowed) {
        if(!allowed) throw SupportException.forbidden("SUPPORT_PERMISSION_REQUIRED","Bạn chưa có quyền thực hiện thao tác hỗ trợ này");
    }
}
