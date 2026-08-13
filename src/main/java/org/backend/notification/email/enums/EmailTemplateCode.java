package org.backend.notification.email.enums;

import lombok.Getter;

import java.util.List;

@Getter
public enum EmailTemplateCode {
    EMAIL_VERIFICATION(
            "Xác thực email tài khoản {{platformName}}",
            "Verify your {{platformName}} account email",
            """
                    <!doctype html>
                    <html lang="vi">
                      <head>
                        <title>Xác thực email - {{platformName}}</title>
                        <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
                        <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                        <style>
                          body, p, h1 { margin: 0; padding: 0; }
                          body {
                            font-family: Arial, Helvetica, sans-serif;
                            line-height: 1.6;
                            color: #1f2937;
                            background-color: #f3f4f6;
                            padding: 20px;
                          }
                          .email-container {
                            max-width: 600px;
                            margin: 0 auto;
                            background-color: #ffffff;
                            border-radius: 8px;
                            overflow: hidden;
                            border: 1px solid #e5e7eb;
                          }
                          .email-header {
                            background-color: #0f766e;
                            padding: 32px 28px;
                            text-align: center;
                          }
                          .email-header h1 {
                            color: #ffffff;
                            font-size: 26px;
                            font-weight: 700;
                          }
                          .email-body { padding: 32px 28px; }
                          .greeting {
                            font-size: 18px;
                            font-weight: 700;
                            margin-bottom: 16px;
                          }
                          .message {
                            font-size: 15px;
                            color: #4b5563;
                            margin-bottom: 24px;
                          }
                          .cta-container {
                            text-align: center;
                            margin: 32px 0;
                          }
                          .cta-button {
                            display: inline-block;
                            padding: 13px 28px;
                            background-color: #0f766e;
                            color: #ffffff !important;
                            text-decoration: none;
                            border-radius: 6px;
                            font-size: 15px;
                            font-weight: 700;
                          }
                          .note {
                            background-color: #ecfdf5;
                            border-left: 4px solid #0f766e;
                            padding: 14px 16px;
                            font-size: 14px;
                            color: #065f46;
                            margin-bottom: 24px;
                          }
                          .fallback-link {
                            word-break: break-all;
                            color: #0f766e;
                            font-size: 13px;
                          }
                          .email-footer {
                            padding: 20px 28px;
                            background-color: #f9fafb;
                            color: #6b7280;
                            font-size: 13px;
                            text-align: center;
                          }
                        </style>
                      </head>
                      <body>
                        <div class="email-container">
                          <div class="email-header">
                            <h1>{{platformName}}</h1>
                          </div>
                          <div class="email-body">
                            <p class="greeting">Xin chào {{fullName}},</p>
                            <p class="message">
                              Cảm ơn bạn đã đăng ký tài khoản {{platformName}}. Vui lòng xác thực email để kích hoạt tài khoản và đăng nhập hệ thống.
                            </p>
                            <div class="cta-container">
                              <a class="cta-button" href="{{verificationUrl}}" target="_blank">Xác thực email</a>
                            </div>
                            <div class="note">
                              Link xác thực sẽ hết hạn sau {{expiresInMinutes}} phút.
                            </div>
                            <p class="message">
                              Nếu nút phía trên không hoạt động, hãy copy đường dẫn sau và mở trên trình duyệt:
                            </p>
                            <p class="fallback-link">{{verificationUrl}}</p>
                          </div>
                          <div class="email-footer">
                            Đây là email tự động từ {{platformName}}. Vui lòng không trả lời email này.
                            Khi cần hỗ trợ, liên hệ {{supportEmail}}.
                          </div>
                        </div>
                      </body>
                    </html>
                    """,
            """
                    <!doctype html>
                    <html lang="en">
                      <head>
                        <title>Email verification - {{platformName}}</title>
                        <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
                      </head>
                      <body>
                        <p>Hello {{fullName}},</p>
                        <p>Please verify your {{platformName}} account email.</p>
                        <p><a href="{{verificationUrl}}">Verify email</a></p>
                        <p>This verification link expires in {{expiresInMinutes}} minutes.</p>
                        <p>{{verificationUrl}}</p>
                      </body>
                    </html>
                    """,
            List.of("platformName", "fullName", "verificationUrl", "expiresInMinutes", "supportEmail"));

    private final String title;
    private final String titleEn;
    private final String content;
    private final String contentEn;
    private final List<String> placeHolders;

    EmailTemplateCode(String title, String titleEn, String content, String contentEn, List<String> placeHolders) {
        this.title = title;
        this.titleEn = titleEn;
        this.content = content;
        this.contentEn = contentEn;
        this.placeHolders = placeHolders;
    }
}
