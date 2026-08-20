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
                          body { margin: 0; padding: 0; background: #f5f8f1; font-family: Arial, Helvetica, sans-serif; color: #14210f; }
                          table { border-collapse: collapse; }
                          a { text-decoration: none; }
                          .wrapper { width: 100%; background: #f5f8f1; padding: 32px 12px; }
                          .container { width: 100%; max-width: 760px; margin: 0 auto; background: #ffffff; border-radius: 18px; overflow: hidden; box-shadow: 0 14px 38px rgba(20, 33, 15, 0.12); }
                          .brand-panel { background: #1f4209; color: #ffffff; padding: 44px 34px; }
                          .logo { font-size: 34px; line-height: 1; font-weight: 800; letter-spacing: 0; margin-bottom: 34px; }
                          .logo-accent { color: #a8f035; }
                          .tagline { font-size: 30px; line-height: 1.25; font-weight: 800; margin: 0 0 26px; }
                          .benefit { font-size: 15px; line-height: 1.5; color: #edf7e8; padding: 9px 0; }
                          .check { display: inline-block; width: 22px; height: 22px; line-height: 22px; text-align: center; border-radius: 50%; background: #a8f035; color: #173506; font-weight: 800; margin-right: 10px; }
                          .content-panel { padding: 44px 36px; background: #ffffff; }
                          .top-line { height: 5px; background: #4b9709; border-radius: 999px; margin-bottom: 30px; }
                          h1 { margin: 0 0 14px; font-size: 28px; line-height: 1.2; color: #14210f; }
                          p { margin: 0; }
                          .hello { font-size: 16px; line-height: 1.7; color: #52624a; margin-bottom: 20px; }
                          .message { font-size: 16px; line-height: 1.7; color: #52624a; margin-bottom: 28px; }
                          .button { display: inline-block; background: #4b9709; color: #ffffff !important; font-size: 16px; font-weight: 700; padding: 15px 28px; border-radius: 10px; box-shadow: 0 8px 18px rgba(75, 151, 9, 0.24); }
                          .note { font-size: 14px; line-height: 1.6; color: #6b7b63; margin-top: 26px; }
                          .footer { font-size: 12px; line-height: 1.6; color: #7b8974; margin-top: 32px; border-top: 1px solid #e5eadf; padding-top: 18px; }
                          @media only screen and (max-width: 640px) {
                            .brand-panel, .content-panel { display: block !important; width: auto !important; padding: 32px 24px !important; }
                            .tagline { font-size: 25px !important; }
                            h1 { font-size: 25px !important; }
                          }
                        </style>
                      </head>
                      <body>
                        <table role="presentation" class="wrapper" width="100%" cellpadding="0" cellspacing="0">
                          <tr>
                            <td align="center">
                              <table role="presentation" class="container" cellpadding="0" cellspacing="0">
                                <tr>
                                  <td class="brand-panel" width="42%" valign="middle">
                                    <div class="logo">Smart<span class="logo-accent">Job</span></div>
                                    <p class="tagline">Công việc phù hợp, tìm thấy nhanh hơn.</p>
                                    <p class="benefit"><span class="check">✓</span>Gợi ý việc làm theo hồ sơ của bạn</p>
                                    <p class="benefit"><span class="check">✓</span>Theo dõi trạng thái ứng tuyển dễ dàng</p>
                                    <p class="benefit"><span class="check">✓</span>Nhận thông báo khi có cơ hội mới</p>
                                  </td>
                                  <td class="content-panel" width="58%" valign="middle">
                                    <div class="top-line"></div>
                                    <h1>Xác thực email</h1>
                                    <p class="hello">Xin chào {{fullName}},</p>
                                    <p class="message">
                                      Cảm ơn bạn đã đăng ký tài khoản {{platformName}}. Vui lòng xác thực email để kích hoạt tài khoản và bắt đầu sử dụng hệ thống.
                                    </p>
                                    <p>
                                      <a class="button" href="{{verificationUrl}}" target="_blank">Xác thực email</a>
                                    </p>
                                    <p class="note">Liên kết xác thực sẽ hết hạn sau {{expiresInMinutes}} phút.</p>
                                    <p class="footer">
                                      Đây là email tự động từ {{platformName}}. Vui lòng không trả lời email này.<br />
                                      Khi cần hỗ trợ, liên hệ {{supportEmail}}.
                                    </p>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                        </table>
                      </body>
                    </html>
                    """,
            """
                    <!doctype html>
                    <html lang="en">
                      <head>
                        <title>Email verification - {{platformName}}</title>
                        <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
                        <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                        <style>
                          body { margin: 0; padding: 0; background: #f5f8f1; font-family: Arial, Helvetica, sans-serif; color: #14210f; }
                          table { border-collapse: collapse; }
                          a { text-decoration: none; }
                          .wrapper { width: 100%; background: #f5f8f1; padding: 32px 12px; }
                          .container { width: 100%; max-width: 760px; margin: 0 auto; background: #ffffff; border-radius: 18px; overflow: hidden; box-shadow: 0 14px 38px rgba(20, 33, 15, 0.12); }
                          .brand-panel { background: #1f4209; color: #ffffff; padding: 44px 34px; }
                          .logo { font-size: 34px; line-height: 1; font-weight: 800; letter-spacing: 0; margin-bottom: 34px; }
                          .logo-accent { color: #a8f035; }
                          .tagline { font-size: 30px; line-height: 1.25; font-weight: 800; margin: 0 0 26px; }
                          .benefit { font-size: 15px; line-height: 1.5; color: #edf7e8; padding: 9px 0; }
                          .check { display: inline-block; width: 22px; height: 22px; line-height: 22px; text-align: center; border-radius: 50%; background: #a8f035; color: #173506; font-weight: 800; margin-right: 10px; }
                          .content-panel { padding: 44px 36px; background: #ffffff; }
                          .top-line { height: 5px; background: #4b9709; border-radius: 999px; margin-bottom: 30px; }
                          h1 { margin: 0 0 14px; font-size: 28px; line-height: 1.2; color: #14210f; }
                          p { margin: 0; }
                          .hello { font-size: 16px; line-height: 1.7; color: #52624a; margin-bottom: 20px; }
                          .message { font-size: 16px; line-height: 1.7; color: #52624a; margin-bottom: 28px; }
                          .button { display: inline-block; background: #4b9709; color: #ffffff !important; font-size: 16px; font-weight: 700; padding: 15px 28px; border-radius: 10px; box-shadow: 0 8px 18px rgba(75, 151, 9, 0.24); }
                          .note { font-size: 14px; line-height: 1.6; color: #6b7b63; margin-top: 26px; }
                          .footer { font-size: 12px; line-height: 1.6; color: #7b8974; margin-top: 32px; border-top: 1px solid #e5eadf; padding-top: 18px; }
                          @media only screen and (max-width: 640px) {
                            .brand-panel, .content-panel { display: block !important; width: auto !important; padding: 32px 24px !important; }
                            .tagline { font-size: 25px !important; }
                            h1 { font-size: 25px !important; }
                          }
                        </style>
                      </head>
                      <body>
                        <table role="presentation" class="wrapper" width="100%" cellpadding="0" cellspacing="0">
                          <tr>
                            <td align="center">
                              <table role="presentation" class="container" cellpadding="0" cellspacing="0">
                                <tr>
                                  <td class="brand-panel" width="42%" valign="middle">
                                    <div class="logo">Smart<span class="logo-accent">Job</span></div>
                                    <p class="tagline">The right job, found faster.</p>
                                    <p class="benefit"><span class="check">✓</span>Job matches based on your profile</p>
                                    <p class="benefit"><span class="check">✓</span>Track the status of every application</p>
                                    <p class="benefit"><span class="check">✓</span>Get notified when a new match appears</p>
                                  </td>
                                  <td class="content-panel" width="58%" valign="middle">
                                    <div class="top-line"></div>
                                    <h1>Verify your email</h1>
                                    <p class="hello">Hello {{fullName}},</p>
                                    <p class="message">
                                      Thanks for creating a {{platformName}} account. Please verify your email to activate your account and start using SmartJob.
                                    </p>
                                    <p>
                                      <a class="button" href="{{verificationUrl}}" target="_blank">Verify email</a>
                                    </p>
                                    <p class="note">This verification link expires in {{expiresInMinutes}} minutes.</p>
                                    <p class="footer">
                                      This is an automated email from {{platformName}}. Please do not reply.<br />
                                      Need help? Contact {{supportEmail}}.
                                    </p>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                        </table>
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
