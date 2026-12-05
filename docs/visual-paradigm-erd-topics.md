# Mô tả Database Diagram (ERD) cho Visual Paradigm AI

Cách dùng: trong VP mở **AI Diagram Generation**, chọn loại **Entity Relationship Diagram**, rồi dán **một** khối mô tả dưới đây vào ô **Topic**.

Bản này viết theo kiểu rút gọn để AI của VP dễ đọc:

- Câu tiếng Anh thường, không dùng ký hiệu như `->`, `[...]`, `PK/FK`.
- Mỗi sơ đồ tối đa 8 bảng, mỗi bảng chỉ giữ các cột chính. Cột còn thiếu thì thêm tay trên sơ đồ.
- Bỏ các cột audit (`created_at`, `last_modified_at`...) và cột xoá mềm `is_deleted`.

Nếu VP vẫn báo lỗi `Cannot read properties of undefined (reading 'function')`, thử đoạn rất ngắn `A users table and an orders table. One user has many orders.` Đoạn ngắn này cũng lỗi thì lỗi nằm ở phía VP (tài khoản, bản quyền, mạng), không phải ở mô tả.

---

## 1. Người dùng và phân quyền

```text
Database for user accounts and authorization.
Table users: id, email, password, full_name, phone, role, active, email_verified.
Table roles: id, name, description.
Table permissions: id, name, description.
Table users_roles: user_id, role_id.
Table roles_permissions: role_id, permission_id.
Table user_settings: id, user_id, language.
Table refresh_tokens: id, user_id, token_hash, expires_at, revoked.
Table user_auth_providers: id, user_id, provider, provider_user_id.
Users and roles are many-to-many through users_roles.
Roles and permissions are many-to-many through roles_permissions.
One user has one user_settings.
One user has many refresh_tokens.
One user has many user_auth_providers.
```

## 2. Công ty và địa chỉ

```text
Database for companies and addresses.
Table users: id, email, full_name, role.
Table companies: id, owner_user_id, address_id, name, tax_code, website, phone, verification_status.
Table addresses: id, province_code, ward_code, detail_address, latitude, longitude.
Table address_provinces: code, name.
Table address_wards: code, province_code, name.
Table company_verification_requests: id, company_id, status, submitted_at, reviewed_at, rejection_reason.
Table company_verification_request_histories: id, verification_request_id, reviewer_user_id, action, note, reviewed_at.
One user owns one company.
One company has one address.
One province has many wards and many addresses.
One ward has many addresses.
One company has many company_verification_requests.
One verification request has many histories.
One admin user reviews many histories.
```

## 3. Tin tuyển dụng

```text
Database for job posts.
Table users: id, email, full_name.
Table companies: id, name.
Table addresses: id, detail_address.
Table employer_posts: id, employer_id, company_id, location_id, salary_id, title, job_type, positions, expire_date, status.
Table employer_post_salaries: id, min, max, currency, salary_mode.
Table post_recruitment_rounds: id, post_id, round_number, opened_at, closed_at, positions.
Table post_moderation_reviews: id, post_id, actor_id, action, new_status, reason.
Table post_daily_stats: post_id, stat_date, detail_views, featured_impressions.
One employer user creates many employer_posts.
One company has many employer_posts.
One employer_post has one address as location.
One employer_post has one salary.
One employer_post has many recruitment rounds.
One employer_post has many moderation reviews.
One employer_post has many daily stats.
```

## 4. Ứng tuyển

```text
Database for job applications.
Table users: id, email, full_name.
Table employer_posts: id, title, status.
Table resumes: id, title, full_name.
Table applications: id, post_id, candidate_id, resume_id, full_name, email, phone, cover_letter, status.
Table application_notes: id, application_id, author_id, content.
Table application_offers: id, application_id, position, salary, start_date, status.
Table application_status_histories: id, application_id, actor_user_id, from_status, to_status.
Table application_ai_assessments: application_id, score, status, scored_at.
One candidate user submits many applications.
One employer_post receives many applications.
One resume is used in many applications.
One application has many notes.
One application has many status histories.
One application has zero or one offer.
One application has zero or one AI assessment.
```

## 5. Phỏng vấn

```text
Database for interviews.
Table users: id, email, full_name.
Table applications: id, status.
Table interviews: id, application_id, employer_id, candidate_id, address_id, round_no, type, status, scheduled_at, duration_minutes.
Table addresses: id, detail_address.
Table interview_feedbacks: id, interview_id, author_id, technical_score, communication_score, result.
Table interview_reschedule_requests: id, interview_id, responded_by, reason, status, selected_time.
Table interview_call_events: id, interview_id, participant_user_id, type, occurred_at.
Table interview_call_billings: id, interview_id, company_id, status, charged_minutes.
One application has many interviews.
One employer user has many interviews.
One candidate user has many interviews.
One interview has zero or one address.
One interview has zero or one feedback.
One interview has many reschedule requests.
One interview has many call events.
One interview has zero or one call billing.
```

## 6. CV, mẫu CV và trợ lý AI

```text
Database for resumes, resume templates and the AI assistant.
Table users: id, email, full_name.
Table resume_templates: id, current_revision_id, code, name, active.
Table resume_template_revisions: id, template_id, revision_no, template_html.
Table resumes: id, user_id, template_revision_id, source_file_id, title, is_primary, full_name, headline, summary.
Table common_files: id, owner_user_id, file_name, content_type, size_bytes.
Table conversations: id, user_id, title, last_message_at.
Table conversation_messages: id, conversation_id, resume_id, role, content.
One user has many resumes.
One template has many revisions.
One template has one current revision.
One template revision is used by many resumes.
One uploaded file is the source of zero or one resume.
One user uploads many files.
One user has many conversations.
One conversation has many messages.
```

## 7. Nội dung CV

```text
Database for resume content.
Table resumes: id, title, full_name, headline.
Table resume_experiences: id, resume_id, company_name, position, start_date, end_date.
Table resume_educations: id, resume_id, school_name, major, start_date, end_date.
Table resume_skills: id, resume_id, name.
Table resume_projects: id, resume_id, name, role, start_date, end_date.
Table resume_certificates: id, resume_id, name, issuer, issued_date.
Table resume_languages: id, resume_id, language_name, score.
Table resume_links: id, resume_id, label, url.
One resume has many experiences.
One resume has many educations.
One resume has many skills.
One resume has many projects.
One resume has many certificates.
One resume has many languages.
One resume has many links.
```

Bảng `resume_section_items` (các mục phụ như giải thưởng, hoạt động) không đưa vào để giữ tối đa 8 bảng. Nếu cần, thêm tay: một resume có nhiều section item.

## 8. Gói dịch vụ và thanh toán

```text
Database for subscriptions and payments.
Table companies: id, name.
Table subscription_plans: id, code, name, monthly_price, post_quota, featured_quota.
Table payment_orders: id, code, company_id, plan_id, subscription_id, amount_vnd, status, paid_at.
Table payment_gateway_logs: id, order_code, gateway, result_code.
Table company_subscriptions: id, company_id, plan_id, starts_at, ends_at, status.
Table subscription_usages: id, subscription_id, feature, quantity, used_at.
Table post_publications: id, post_id, subscription_id, starts_at, ends_at.
Table employer_posts: id, title.
One company has many payment orders.
One company has many subscriptions.
One plan is used in many payment orders.
One plan is used in many subscriptions.
One payment order creates zero or one subscription.
One payment order has many gateway logs.
One subscription has many usages.
One subscription has many post publications.
One employer_post has many post publications.
```

Các bảng `billing_periods` (kỳ thanh toán và giảm giá) và `post_featured_periods` (giống `post_publications`, dùng cho tin nổi bật) không đưa vào. Nếu cần, thêm tay vào sơ đồ.

## 9. Hệ thống

```text
Database for system tables.
Table users: id, email, full_name, role.
Table notifications: id, recipient_id, type, title, content, link, read_at.
Table admin_audit_events: id, actor_id, action, target_type, target_id, occurred_at.
Table email_templates: id, code, title, content.
Table lookup_values: id, lookup_type, code, name, active.
One user receives many notifications.
One admin user creates many audit events.
Email templates and lookup values have no relationships.
```

---

## Lưu ý

- Mô tả lấy từ các entity trong `src/main/java` và câu lệnh SQL trong code, chưa đối chiếu với DB thật. Tên cột khoá ngoại có `@JoinColumn` đã được kiểm tra; các cột chỉ lưu id thì suy từ tên trường.
- Kết quả của VP chỉ là bản nháp: đối chiếu lại với code, thêm cột còn thiếu, rồi dùng **Layout** để sắp xếp.
