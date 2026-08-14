package org.backend.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorMessage {
    BAD_REQUEST("Yêu cầu không hợp lệ"),
    VALIDATION_FAILED("Dữ liệu không hợp lệ"),
    UNAUTHORIZED("Bạn cần đăng nhập để thực hiện thao tác này"),
    FORBIDDEN("Bạn không có quyền thực hiện thao tác này"),
    RESOURCE_NOT_FOUND("Không tìm thấy dữ liệu"),
    CONFLICT("Dữ liệu đã tồn tại"),
    USER_NOT_FOUND("Không tìm thấy người dùng"),
    USER_ALREADY_EXISTS("Người dùng đã tồn tại"),
    EMAIL_ALREADY_EXISTS("Email đã tồn tại"),
    PHONE_ALREADY_EXISTS("Số điện thoại đã tồn tại"),
    INVALID_USERNAME_OR_PASSWORD("Tên đăng nhập hoặc mật khẩu không đúng"),
    ACCOUNT_INACTIVE("Tài khoản đã bị khóa hoặc chưa được kích hoạt"),
    INVALID_TOKEN("Token không hợp lệ"),
    INVALID_GOOGLE_TOKEN("Token Google không hợp lệ"),
    REFRESH_TOKEN_EXPIRED("Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại"),
    PASSWORD_NOT_MATCH("Mật khẩu xác nhận không khớp"),
    CURRENT_PASSWORD_INVALID("Mật khẩu hiện tại không đúng"),
    METHOD_NOT_ALLOWED("Phương thức không được hỗ trợ"),
    UNSUPPORTED_MEDIA_TYPE("Định dạng nội dung không được hỗ trợ"),
    INVALID_REQUEST_BODY("Body request không hợp lệ"),
    INTERNAL_SERVER_ERROR("Hệ thống đang gặp sự cố, vui lòng thử lại sau");

    private final String message;
}
