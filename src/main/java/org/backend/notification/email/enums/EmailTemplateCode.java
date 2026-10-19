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
            List.of("platformName", "fullName", "verificationUrl", "expiresInMinutes", "supportEmail")),
    APPLICATION_SUBMITTED(
            "Bạn đã ứng tuyển {{postTitle}}",
            "You applied for {{postTitle}}",
            layout("vi", "Nộp hồ sơ thành công", """
                    <p>Xin chào {{fullName}},</p>
                    <p>Hồ sơ của bạn cho vị trí <b>{{postTitle}}</b> tại <b>{{companyName}}</b> đã được gửi tới nhà tuyển dụng.</p>
                    <p>Bạn sẽ nhận được email khi trạng thái hồ sơ thay đổi.</p>
                    <p><a class="button" href="{{applicationUrl}}" target="_blank">Xem hồ sơ đã nộp</a></p>
                    """),
            layout("en", "Application submitted", """
                    <p>Hello {{fullName}},</p>
                    <p>Your application for <b>{{postTitle}}</b> at <b>{{companyName}}</b> has been sent to the employer.</p>
                    <p>We will email you when the application status changes.</p>
                    <p><a class="button" href="{{applicationUrl}}" target="_blank">View application</a></p>
                    """),
            List.of("platformName", "fullName", "postTitle", "companyName", "applicationUrl", "supportEmail")),
    APPLICATION_NEW_CANDIDATE(
            "Ứng viên mới cho {{postTitle}}",
            "New candidate for {{postTitle}}",
            layout("vi", "Có ứng viên mới", """
                    <p>Xin chào {{employerName}},</p>
                    <p><b>{{candidateName}}</b> vừa ứng tuyển vị trí <b>{{postTitle}}</b>.</p>
                    <p><a class="button" href="{{applicationUrl}}" target="_blank">Xem hồ sơ</a></p>
                    """),
            layout("en", "New candidate", """
                    <p>Hello {{employerName}},</p>
                    <p><b>{{candidateName}}</b> has just applied for <b>{{postTitle}}</b>.</p>
                    <p><a class="button" href="{{applicationUrl}}" target="_blank">View application</a></p>
                    """),
            List.of("platformName", "employerName", "candidateName", "postTitle", "applicationUrl", "supportEmail")),
    APPLICATION_STATUS_CHANGED(
            "Cập nhật hồ sơ {{postTitle}}: {{statusLabel}}",
            "Application update for {{postTitle}}: {{statusLabel}}",
            layout("vi", "{{statusLabel}}", """
                    <p>Xin chào {{fullName}},</p>
                    <p>Hồ sơ của bạn cho vị trí <b>{{postTitle}}</b> tại <b>{{companyName}}</b> đã chuyển sang trạng thái <b>{{statusLabel}}</b>.</p>
                    <p>{{message}}</p>
                    <p><a class="button" href="{{applicationUrl}}" target="_blank">Xem hồ sơ</a></p>
                    """),
            layout("en", "{{statusLabel}}", """
                    <p>Hello {{fullName}},</p>
                    <p>Your application for <b>{{postTitle}}</b> at <b>{{companyName}}</b> is now <b>{{statusLabel}}</b>.</p>
                    <p>{{message}}</p>
                    <p><a class="button" href="{{applicationUrl}}" target="_blank">View application</a></p>
                    """),
            List.of("platformName", "fullName", "postTitle", "companyName", "statusLabel", "message",
                    "applicationUrl", "supportEmail")),
    APPLICATION_WITHDRAWN(
            "Ứng viên đã rút hồ sơ {{postTitle}}",
            "Candidate withdrew from {{postTitle}}",
            layout("vi", "Ứng viên rút hồ sơ", """
                    <p>Xin chào {{employerName}},</p>
                    <p><b>{{candidateName}}</b> đã rút hồ sơ ứng tuyển vị trí <b>{{postTitle}}</b>.</p>
                    <p>{{withdrawReason}}</p>
                    <p><a class="button" href="{{applicationUrl}}" target="_blank">Xem hồ sơ</a></p>
                    """),
            layout("en", "Candidate withdrew", """
                    <p>Hello {{employerName}},</p>
                    <p><b>{{candidateName}}</b> has withdrawn the application for <b>{{postTitle}}</b>.</p>
                    <p>{{withdrawReason}}</p>
                    <p><a class="button" href="{{applicationUrl}}" target="_blank">View application</a></p>
                    """),
            List.of("platformName", "employerName", "candidateName", "postTitle", "withdrawReason",
                    "applicationUrl", "supportEmail")),
    INTERVIEW_INVITED(
            "Lời mời phỏng vấn {{postTitle}}",
            "Interview invitation for {{postTitle}}",
            layout("vi", "Mời phỏng vấn", """
                    <p>Xin chào {{fullName}},</p>
                    <p><b>{{companyName}}</b> mời bạn phỏng vấn vị trí <b>{{postTitle}}</b>.</p>
                    <p>{{roundTitle}} · {{time}} · {{duration}}</p>
                    <p>{{formatBlock}}</p>
                    <p>{{note}}</p>
                    <p>Vui lòng xác nhận tham gia, hoặc đề xuất giờ khác nếu bạn bận.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xem lịch phỏng vấn</a></p>
                    """),
            layout("en", "Interview invitation", """
                    <p>Hello {{fullName}},</p>
                    <p><b>{{companyName}}</b> invites you to an interview for <b>{{postTitle}}</b>.</p>
                    <p>{{roundTitle}} · {{time}} · {{duration}}</p>
                    <p>{{formatBlock}}</p>
                    <p>{{note}}</p>
                    <p>Please confirm your attendance, or propose another time if you are busy.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">View interview</a></p>
                    """),
            List.of("platformName", "fullName", "postTitle", "companyName", "roundNo", "roundTitle", "time",
                    "duration", "formatBlock", "note", "interviewUrl", "supportEmail")),
    INTERVIEW_RESCHEDULED(
            "Lịch phỏng vấn {{postTitle}} đã được dời",
            "Interview for {{postTitle}} was rescheduled",
            layout("vi", "Lịch phỏng vấn đã thay đổi", """
                    <p>Xin chào {{fullName}},</p>
                    <p><b>{{companyName}}</b> đã dời lịch phỏng vấn vị trí <b>{{postTitle}}</b> sang:</p>
                    <p>{{roundTitle}} · {{time}} · {{duration}}</p>
                    <p>{{formatBlock}}</p>
                    <p>{{note}}</p>
                    <p>Vui lòng xác nhận lại lịch mới.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xác nhận lịch mới</a></p>
                    """),
            layout("en", "Interview rescheduled", """
                    <p>Hello {{fullName}},</p>
                    <p><b>{{companyName}}</b> has moved your interview for <b>{{postTitle}}</b> to:</p>
                    <p>{{roundTitle}} · {{time}} · {{duration}}</p>
                    <p>{{formatBlock}}</p>
                    <p>{{note}}</p>
                    <p>Please confirm the new schedule.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Confirm new time</a></p>
                    """),
            List.of("platformName", "fullName", "postTitle", "companyName", "roundNo", "roundTitle", "time",
                    "duration", "formatBlock", "note", "interviewUrl", "supportEmail")),
    INTERVIEW_UPDATED(
            "Cập nhật thông tin phỏng vấn {{postTitle}}",
            "Interview details updated for {{postTitle}}",
            layout("vi", "Thông tin phỏng vấn đã cập nhật", """
                    <p>Xin chào {{fullName}},</p>
                    <p><b>{{companyName}}</b> đã cập nhật thông tin buổi phỏng vấn vị trí <b>{{postTitle}}</b>. Giờ phỏng vấn không đổi.</p>
                    <p>{{roundTitle}} · {{time}} · {{duration}}</p>
                    <p>{{formatBlock}}</p>
                    <p>{{note}}</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xem lịch phỏng vấn</a></p>
                    """),
            layout("en", "Interview details updated", """
                    <p>Hello {{fullName}},</p>
                    <p><b>{{companyName}}</b> has updated the details of your interview for <b>{{postTitle}}</b>. The time is unchanged.</p>
                    <p>{{roundTitle}} · {{time}} · {{duration}}</p>
                    <p>{{formatBlock}}</p>
                    <p>{{note}}</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">View interview</a></p>
                    """),
            List.of("platformName", "fullName", "postTitle", "companyName", "roundNo", "roundTitle", "time",
                    "duration", "formatBlock", "note", "interviewUrl", "supportEmail")),
    INTERVIEW_CONFIRMED(
            "{{candidateName}} đã xác nhận lịch phỏng vấn",
            "{{candidateName}} confirmed the interview",
            layout("vi", "Ứng viên đã xác nhận", """
                    <p>Xin chào {{employerName}},</p>
                    <p><b>{{candidateName}}</b> đã xác nhận tham gia phỏng vấn vị trí <b>{{postTitle}}</b> lúc <b>{{time}}</b>.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xem lịch phỏng vấn</a></p>
                    """),
            layout("en", "Candidate confirmed", """
                    <p>Hello {{employerName}},</p>
                    <p><b>{{candidateName}}</b> has confirmed the interview for <b>{{postTitle}}</b> at <b>{{time}}</b>.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">View interview</a></p>
                    """),
            List.of("platformName", "employerName", "candidateName", "postTitle", "time", "interviewUrl",
                    "supportEmail")),
    INTERVIEW_DECLINED(
            "{{candidateName}} từ chối tham gia phỏng vấn",
            "{{candidateName}} declined the interview",
            layout("vi", "Ứng viên từ chối tham gia", """
                    <p>Xin chào {{employerName}},</p>
                    <p><b>{{candidateName}}</b> đã từ chối tham gia buổi phỏng vấn vị trí <b>{{postTitle}}</b> lúc <b>{{time}}</b>. {{afterConfirm}}</p>
                    <p>Lý do: {{reason}}</p>
                    <p>Bạn có thể tạo lịch khác hoặc cập nhật trạng thái hồ sơ.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xem lịch phỏng vấn</a></p>
                    """),
            layout("en", "Candidate declined", """
                    <p>Hello {{employerName}},</p>
                    <p><b>{{candidateName}}</b> has declined the interview for <b>{{postTitle}}</b> at <b>{{time}}</b>. {{afterConfirm}}</p>
                    <p>Reason: {{reason}}</p>
                    <p>You can schedule another time or update the application status.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">View interview</a></p>
                    """),
            List.of("platformName", "employerName", "candidateName", "postTitle", "time", "reason", "afterConfirm",
                    "interviewUrl", "supportEmail")),
    INTERVIEW_RESCHEDULE_REQUESTED(
            "{{candidateName}} đề xuất giờ phỏng vấn khác",
            "{{candidateName}} proposed another interview time",
            layout("vi", "Ứng viên đề xuất giờ khác", """
                    <p>Xin chào {{employerName}},</p>
                    <p><b>{{candidateName}}</b> không tham gia được buổi phỏng vấn vị trí <b>{{postTitle}}</b> lúc <b>{{currentTime}}</b> và đề xuất:</p>
                    <p><b>{{proposedTimes}}</b></p>
                    <p>Lý do: {{reason}}</p>
                    <p>Vui lòng chọn một giờ, giữ giờ cũ hoặc dời sang giờ khác.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xử lý đề xuất</a></p>
                    """),
            layout("en", "New time proposed", """
                    <p>Hello {{employerName}},</p>
                    <p><b>{{candidateName}}</b> cannot attend the interview for <b>{{postTitle}}</b> at <b>{{currentTime}}</b> and proposed:</p>
                    <p><b>{{proposedTimes}}</b></p>
                    <p>Reason: {{reason}}</p>
                    <p>Please pick one of these times, keep the current time or reschedule.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Review proposal</a></p>
                    """),
            List.of("platformName", "employerName", "candidateName", "postTitle", "time", "currentTime",
                    "proposedTimes", "reason", "interviewUrl", "supportEmail")),
    INTERVIEW_RESCHEDULE_ACCEPTED(
            "Giờ phỏng vấn mới cho {{postTitle}}",
            "New interview time for {{postTitle}}",
            layout("vi", "Nhà tuyển dụng đã chọn giờ của bạn", """
                    <p>Xin chào {{fullName}},</p>
                    <p><b>{{companyName}}</b> đã chọn giờ bạn đề xuất cho buổi phỏng vấn vị trí <b>{{postTitle}}</b>:</p>
                    <p><b>{{time}}</b> · {{duration}}</p>
                    <p>{{formatBlock}}</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xem lịch phỏng vấn</a></p>
                    """),
            layout("en", "Your proposed time was accepted", """
                    <p>Hello {{fullName}},</p>
                    <p><b>{{companyName}}</b> has accepted your proposed time for the interview for <b>{{postTitle}}</b>:</p>
                    <p><b>{{time}}</b> · {{duration}}</p>
                    <p>{{formatBlock}}</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">View interview</a></p>
                    """),
            List.of("platformName", "fullName", "postTitle", "companyName", "time", "duration", "formatBlock",
                    "interviewUrl", "supportEmail")),
    INTERVIEW_RESCHEDULE_REJECTED(
            "Đề xuất đổi giờ phỏng vấn {{postTitle}} chưa được chấp nhận",
            "Your new time for {{postTitle}} was not accepted",
            layout("vi", "Giữ giờ phỏng vấn cũ", """
                    <p>Xin chào {{fullName}},</p>
                    <p>Nhà tuyển dụng chưa thể đổi giờ phỏng vấn vị trí <b>{{postTitle}}</b> và mong bạn tham gia vào giờ cũ: <b>{{time}}</b>.</p>
                    <p>{{note}}</p>
                    <p>Vui lòng xác nhận, từ chối tham gia, hoặc đề xuất lại nếu còn lượt.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xem lịch phỏng vấn</a></p>
                    """),
            layout("en", "Original time kept", """
                    <p>Hello {{fullName}},</p>
                    <p>The employer cannot move the interview for <b>{{postTitle}}</b> and hopes you can attend at the original time: <b>{{time}}</b>.</p>
                    <p>{{note}}</p>
                    <p>Please confirm, decline, or propose again if you still have requests left.</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">View interview</a></p>
                    """),
            List.of("platformName", "fullName", "postTitle", "companyName", "time", "note", "interviewUrl",
                    "supportEmail")),
    INTERVIEW_CANCELLED(
            "Buổi phỏng vấn {{postTitle}} đã bị hủy",
            "Interview for {{postTitle}} was cancelled",
            layout("vi", "Buổi phỏng vấn đã bị hủy", """
                    <p>Xin chào {{fullName}},</p>
                    <p><b>{{companyName}}</b> đã hủy buổi phỏng vấn vị trí <b>{{postTitle}}</b> lúc <b>{{time}}</b>.</p>
                    <p>Lý do: {{reason}}</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xem chi tiết</a></p>
                    """),
            layout("en", "Interview cancelled", """
                    <p>Hello {{fullName}},</p>
                    <p><b>{{companyName}}</b> has cancelled the interview for <b>{{postTitle}}</b> at <b>{{time}}</b>.</p>
                    <p>Reason: {{reason}}</p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">View details</a></p>
                    """),
            List.of("platformName", "fullName", "postTitle", "companyName", "time", "reason", "interviewUrl",
                    "supportEmail")),
    INTERVIEW_REMINDER_CANDIDATE(
            "Nhắc lịch: phỏng vấn {{postTitle}} lúc {{time}}",
            "Reminder: {{postTitle}} interview at {{time}}",
            layout("vi", "Sắp đến giờ phỏng vấn", """
                    <p>Xin chào {{fullName}},</p>
                    <p>Bạn có lịch phỏng vấn vị trí <b>{{postTitle}}</b> tại <b>{{companyName}}</b>.</p>
                    <p>{{roundTitle}} · {{time}} · {{duration}}</p>
                    <p>{{formatBlock}}</p>
                    <p>{{note}}</p>
                    <p><b>{{notConfirmed}}</b></p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xem lịch phỏng vấn</a></p>
                    """),
            layout("en", "Your interview is coming up", """
                    <p>Hello {{fullName}},</p>
                    <p>You have an interview for <b>{{postTitle}}</b> at <b>{{companyName}}</b>.</p>
                    <p>{{roundTitle}} · {{time}} · {{duration}}</p>
                    <p>{{formatBlock}}</p>
                    <p>{{note}}</p>
                    <p><b>{{notConfirmed}}</b></p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">View interview</a></p>
                    """),
            List.of("platformName", "fullName", "postTitle", "companyName", "roundTitle", "time", "duration",
                    "formatBlock", "note", "notConfirmed", "interviewUrl", "supportEmail")),
    INTERVIEW_REMINDER_EMPLOYER(
            "Nhắc lịch: phỏng vấn {{candidateName}} lúc {{time}}",
            "Reminder: interview with {{candidateName}} at {{time}}",
            layout("vi", "Sắp đến giờ phỏng vấn", """
                    <p>Xin chào {{employerName}},</p>
                    <p>Bạn có lịch phỏng vấn <b>{{candidateName}}</b> cho vị trí <b>{{postTitle}}</b> lúc <b>{{time}}</b>.</p>
                    <p>{{formatBlock}}</p>
                    <p>Trạng thái: <b>{{status}}</b></p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">Xem lịch phỏng vấn</a></p>
                    """),
            layout("en", "Your interview is coming up", """
                    <p>Hello {{employerName}},</p>
                    <p>You have an interview with <b>{{candidateName}}</b> for <b>{{postTitle}}</b> at <b>{{time}}</b>.</p>
                    <p>{{formatBlock}}</p>
                    <p>Status: <b>{{status}}</b></p>
                    <p><a class="button" href="{{interviewUrl}}" target="_blank">View interview</a></p>
                    """),
            List.of("platformName", "employerName", "candidateName", "postTitle", "time", "formatBlock", "status",
                    "interviewUrl", "supportEmail"));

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

    private static String layout(String language, String heading, String body) {
        String footer = "en".equals(language)
                ? "This is an automated email from {{platformName}}. Please do not reply.<br />Need help? Contact {{supportEmail}}."
                : "Đây là email tự động từ {{platformName}}. Vui lòng không trả lời email này.<br />Khi cần hỗ trợ, liên hệ {{supportEmail}}.";
        return """
                <!doctype html>
                <html lang="[[language]]">
                  <head>
                    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
                    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                    <style>
                      body { margin: 0; padding: 0; background: #f5f8f1; font-family: Arial, Helvetica, sans-serif; color: #14210f; }
                      a { text-decoration: none; }
                      .wrapper { padding: 32px 12px; }
                      .container { max-width: 640px; margin: 0 auto; background: #ffffff; border-radius: 18px; overflow: hidden; box-shadow: 0 14px 38px rgba(20, 33, 15, 0.12); }
                      .brand { background: #1f4209; color: #ffffff; padding: 24px 32px; font-size: 28px; font-weight: 800; }
                      .brand span { color: #a8f035; }
                      .content { padding: 32px; font-size: 16px; line-height: 1.7; color: #52624a; }
                      h1 { margin: 0 0 16px; font-size: 24px; color: #14210f; }
                      .button { display: inline-block; background: #4b9709; color: #ffffff !important; font-weight: 700; padding: 12px 24px; border-radius: 10px; }
                      .footer { font-size: 12px; color: #7b8974; margin-top: 28px; border-top: 1px solid #e5eadf; padding-top: 16px; }
                    </style>
                  </head>
                  <body>
                    <div class="wrapper">
                      <div class="container">
                        <div class="brand">Smart<span>Job</span></div>
                        <div class="content">
                          <h1>[[heading]]</h1>
                          [[body]]
                          <p class="footer">[[footer]]</p>
                        </div>
                      </div>
                    </div>
                  </body>
                </html>
                """
                .replace("[[language]]", language)
                .replace("[[heading]]", heading)
                .replace("[[body]]", body)
                .replace("[[footer]]", footer);
    }
}
