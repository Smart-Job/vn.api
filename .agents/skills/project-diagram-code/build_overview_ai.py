#!/usr/bin/env python3
"""Build a goal-level Smart Job overview for Visual Paradigm AI Diagram Generation."""

import argparse
import json
from pathlib import Path


HERE = Path(__file__).resolve().parent
SOURCE = HERE / "examples" / "smart-job-overview-use-cases.json"
OUTPUT = HERE.parents[2] / "docs" / "diagrams"

# Model user goals. A reference image illustrates layout, not the project's use cases.
GOALS = [
    ("candidate_register", "Người tìm việc đăng ký và xác minh tài khoản", ["candidate"], ["register_account", "verify_email"]),
    ("employer_register", "Nhà tuyển dụng đăng ký và xác minh tài khoản", ["employer"], ["register_account", "verify_email"]),
    ("candidate_login", "Người tìm việc đăng nhập", ["candidate"], ["login"]),
    ("employer_login", "Nhà tuyển dụng đăng nhập", ["employer"], ["login"]),
    ("admin_login", "Quản trị viên đăng nhập", ["admin"], ["login"]),
    ("google_login", "Đăng nhập bằng Google", ["candidate", "google"], ["google_login"]),
    ("candidate_logout", "Người tìm việc đăng xuất", ["candidate"], ["logout"]),
    ("employer_logout", "Nhà tuyển dụng đăng xuất", ["employer"], ["logout"]),
    ("admin_logout", "Quản trị viên đăng xuất", ["admin"], ["logout"]),
    ("candidate_account", "Cập nhật hồ sơ người tìm việc", ["candidate"], ["manage_account", "change_password"]),
    ("employer_account", "Cập nhật hồ sơ nhà tuyển dụng", ["employer"], ["manage_account", "change_password"]),
    ("admin_account", "Cập nhật hồ sơ quản trị viên", ["admin"], ["manage_account", "change_password"]),
    ("company", "Quản lý hồ sơ công ty", ["employer"], ["manage_company"]),
    ("company_verification", "Gửi hồ sơ xác minh nhà tuyển dụng", ["employer"], ["company_verification"]),
    ("discover", "Tìm kiếm tin tuyển dụng và công ty", ["candidate"], ["discover_jobs"]),
    ("posts", "Đăng và quản lý tin tuyển dụng", ["employer"], ["manage_posts", "feature_post"]),
    ("cv", "Tạo, nhập và quản lý CV", ["candidate"], ["manage_cv"]),
    ("applications", "Nộp và quản lý đơn ứng tuyển", ["candidate"], ["apply", "track_application", "respond_offer"]),
    ("candidates", "Xem và xử lý hồ sơ ứng viên", ["employer"], ["review_candidates", "process_applications"]),
    ("score_cv", "Chấm CV ứng tuyển bằng AI", ["ai"], ["ai_assessment"]),
    ("review_ai", "Xem kết quả chấm CV bằng AI", ["employer"], ["ai_assessment"]),
    ("employer_interviews", "Lên lịch và quản lý phỏng vấn", ["employer"], ["manage_interviews"]),
    ("candidate_interview", "Người tìm việc tham gia phỏng vấn", ["candidate", "videosdk"], ["respond_interview", "join_online_interview"]),
    ("employer_interview", "Nhà tuyển dụng tham gia phỏng vấn", ["employer", "videosdk"], ["join_online_interview"]),
    ("career_ai", "Sử dụng trợ lý tìm việc AI", ["candidate", "ai"], ["ai_assistant", "job_recommendations"]),
    ("candidate_notifications", "Xem và quản lý thông báo người tìm việc", ["candidate"], ["notifications"]),
    ("employer_notifications", "Xem và quản lý thông báo nhà tuyển dụng", ["employer"], ["notifications"]),
    ("admin_notifications", "Xem và quản lý thông báo quản trị viên", ["admin"], ["notifications"]),
    ("payment", "Mua gói dịch vụ và thanh toán", ["employer", "vnpay"], ["buy_vip", "quote_plan"]),
    ("admin_payment", "Quản lý gói dịch vụ và giao dịch", ["admin"], ["manage_payments"]),
    ("users", "Quản lý người dùng", ["admin"], ["manage_users"]),
    ("moderation", "Kiểm duyệt công ty và tin tuyển dụng", ["admin"], ["moderate"]),
    ("candidate_chat", "Người tìm việc nhắn tin với nhà tuyển dụng", ["candidate"], ["recruitment_chat"]),
    ("employer_chat", "Nhà tuyển dụng trao đổi với người tìm việc", ["employer"], ["recruitment_chat"]),
]

MODULES = [
    ("Đăng ký, xác thực và đăng nhập", ("candidate_register", "employer_register", "candidate_login", "employer_login", "admin_login", "google_login", "candidate_logout", "employer_logout", "admin_logout")),
    ("Cập nhật hồ sơ người dùng", ("candidate_account", "employer_account", "admin_account")),
    ("Tạo công ty và xác minh nhà tuyển dụng", ("company", "company_verification")),
    ("Đăng, tìm kiếm và kiểm duyệt tin tuyển dụng", ("discover", "posts")),
    ("Tạo, nhập và quản lý CV", ("cv",)),
    ("Nộp và quản lý đơn ứng tuyển", ("applications", "candidates")),
    ("Chấm CV bằng AI", ("score_cv", "review_ai")),
    ("Lên lịch và tham gia phỏng vấn", ("employer_interviews", "candidate_interview", "employer_interview")),
    ("Sử dụng trợ lý tìm việc AI", ("career_ai",)),
    ("Nhận và quản lý thông báo", ("candidate_notifications", "employer_notifications", "admin_notifications")),
    ("Mua gói dịch vụ và thanh toán", ("payment", "admin_payment")),
    ("Quản trị người dùng, công ty và tin tuyển dụng", ("users", "moderation")),
    ("Người tìm việc nhắn tin với nhà tuyển dụng", ("candidate_chat", "employer_chat")),
]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--style", choices=("reference", "uml"), default="reference")
    args = parser.parse_args()
    reference_style = args.style == "reference"
    slug = "smart-job-overview-ai-use-cases" if reference_style else "smart-job-overview-uml-use-cases"
    target = OUTPUT / f"{slug}.json"
    source = json.loads(SOURCE.read_text(encoding="utf-8"))
    original = {case["id"]: case for case in source["usecases"]}
    actor_ids = ("candidate", "google", "ai", "employer", "vnpay", "videosdk", "admin")
    actors = [dict(next(actor for actor in source["actors"] if actor["id"] == aid)) for aid in actor_ids]
    module_by_id = {case_id: title for title, case_ids in MODULES for case_id in case_ids}
    if reference_style:
        placement = {"candidate": ("left", 680), "employer": ("right", 680), "admin": ("left", 210)}
        for actor in actors:
            if actor["id"] in placement:
                actor["side"], actor["y"] = placement[actor["id"]]
    public_goals = {
        "candidate_register", "employer_register", "candidate_verify", "employer_verify",
        "candidate_login", "employer_login", "admin_login", "google_login",
        "discover", "career_ai",
    }
    cases = []
    protected_goals = []
    for ident, label, associated, source_ids in GOALS:
        evidence = []
        for source_id in source_ids:
            evidence.extend(original[source_id]["evidence"])
        login_index = {"candidate_login": 0, "employer_login": 1, "admin_login": 2}
        if ident in login_index:
            evidence = [original["login"]["evidence"][login_index[ident]]]
        if ident in ("candidate_register", "employer_register"):
            evidence = [original["register_account"]["evidence"][0 if ident == "candidate_register" else 1],
                        *original["verify_email"]["evidence"]]
        if ident == "cv":
            evidence.append({"path": "src/main/java/org/backend/resume/controller/ResumeController.java",
                             "find": '@PostMapping(value = "/import"'})
        if ident == "score_cv":
            evidence = [{"path": "src/main/java/org/backend/application/event/ApplicationAiAssessmentListener.java",
                         "find": "if (assessable(event)) scorer.score(event.applicationId());"},
                        {"path": "src/main/java/org/backend/application/service/ApplicationAiScorer.java",
                         "find": "llmClient.generate(request)"}]
        if ident in ("candidate_interview", "employer_interview"):
            join_evidence = original["join_online_interview"]["evidence"]
            evidence = (
                original["respond_interview"]["evidence"] + [join_evidence[0], join_evidence[2]]
                if ident == "candidate_interview" else [join_evidence[1], join_evidence[2]]
            )
        role_actor = next((aid for aid in associated if aid in ("candidate", "employer", "admin")), None)
        if reference_style and ident not in ("candidate_login", "employer_login", "admin_login"):
            visible_actors = [aid for aid in associated if aid not in ("candidate", "employer", "admin")]
            if ident != "google_login" and role_actor is not None:
                protected_goals.append((ident, role_actor))
        else:
            visible_actors = associated
        cases.append({"id": ident, "label": label, "actors": visible_actors,
                      "role_owner": role_actor,
                      "module": module_by_id[ident],
                      "layout_side": "left" if role_actor in ("candidate", "admin") else "right",
                      "precondition": "Đã đăng nhập đúng vai trò" if ident not in public_goals else "",
                      "evidence": evidence})
    if reference_style:
        role_order = {"admin": 0, "candidate": 1, "employer": 2}
        cases.sort(key=lambda case: role_order.get(case["role_owner"], 3))
    relations = [
        {
            "kind": "extend", "from": "google_login", "to": "candidate_login",
            "evidence": original["google_login"]["evidence"],
        },
    ]
    if reference_style:
        role_logins = {"candidate": "candidate_login", "employer": "employer_login", "admin": "admin_login"}
        auth_evidence = [{
            "path": "src/main/java/org/backend/common/config/SecurityConfig.java",
            "find": ".anyRequest().authenticated()",
        }]
        relations.extend(
            {"kind": "extend", "from": case_id, "to": role_logins[role], "evidence": auth_evidence}
            for case_id, role in protected_goals
        )
    model = {
        "slug": slug,
        "title": source["title"],
        "layout": "wide",
        "auth_style": "role_hub" if reference_style else "precondition",
        "actors": actors,
        "usecases": cases,
        "relations": relations,
    }
    target.write_text(json.dumps(model, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(target)
    print(f"{len(actors)} actors, {len(cases)} goal-level use cases, {len(relations)} include/extend")


if __name__ == "__main__":
    main()
