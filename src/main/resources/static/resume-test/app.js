"use strict";

const API_ROOT = "/api/v1";
const COLLECTION_KEYS = [
  "links", "experiences", "educations", "skills", "projects",
  "certificates", "languages", "sectionItems"
];
const TOKEN_KEYS = { job: "resumeTest.jobToken", admin: "resumeTest.adminToken" };
const state = {
  templates: [],
  sections: [],
  adminTemplates: [],
  currentId: null,
  currentVersionNo: null
};

const $ = (id) => document.getElementById(id);
const fieldValue = (id) => $(id).value.trim();
const numberValue = (id, label) => {
  const value = Number($(id).value);
  if (!Number.isSafeInteger(value) || value < 1) throw new Error(`${label} phải là số nguyên dương.`);
  return value;
};

function feedback(message, isError = false) {
  const element = $("feedback");
  element.textContent = message;
  element.classList.toggle("error", isError);
}

function roundtripStatus(id, message, matches = null) {
  const element = $(id);
  element.textContent = message;
  element.classList.toggle("match", matches === true);
  element.classList.toggle("mismatch", matches === false);
}

function compareHtml(kind, sent, returned) {
  const version = kind === "version";
  const label = version ? "HTML version" : "HTML template";
  const stored = typeof returned === "string" ? returned : "";
  $(version ? "html-returned" : "template-returned").value = stored;
  const matches = typeof returned === "string" && sent === returned;
  let message = `${label} ${matches ? "khớp chính xác" : "KHÁC"} với chuỗi đã gửi (${sent.length} ký tự gửi, ${stored.length} ký tự nhận).`;
  if (!matches) {
    let index = 0;
    while (index < Math.min(sent.length, stored.length) && sent[index] === stored[index]) index++;
    message += ` Vị trí khác đầu tiên: ${index + 1}.`;
  }
  roundtripStatus(version ? "html-roundtrip" : "template-roundtrip", message, matches);
  return matches;
}

function logResponse(method, path, status, response) {
  const output = JSON.stringify(response, null, 2) || String(response);
  const entry = `${new Date().toLocaleTimeString("vi-VN")}  ${method} ${path}  → ${status}\n${output.slice(0, 7000)}`;
  const log = $("api-log");
  const previous = log.textContent === "Chưa có request." ? "" : log.textContent;
  log.textContent = `${entry}\n\n${previous}`.slice(0, 40000);
}

function token(role) {
  const value = sessionStorage.getItem(TOKEN_KEYS[role]);
  if (!value) throw new Error(`Hãy đăng nhập hoặc dán access token cho vai trò ${role === "job" ? "ứng viên" : "admin"}.`);
  return value;
}

function refreshAuthState() {
  $("job-state").textContent = sessionStorage.getItem(TOKEN_KEYS.job) ? "Ứng viên: đã có token" : "Ứng viên: chưa đăng nhập";
  $("admin-state").textContent = sessionStorage.getItem(TOKEN_KEYS.admin) ? "Admin: đã có token" : "Admin: chưa đăng nhập";
}

async function api(role, method, path, body) {
  const headers = { Accept: "application/json", Authorization: `Bearer ${token(role)}` };
  const options = { method, headers };
  if (body instanceof FormData) {
    options.body = body;
  } else if (body !== undefined) {
    headers["Content-Type"] = "application/json";
    options.body = JSON.stringify(body);
  }
  const response = await fetch(API_ROOT + path, options);
  const raw = await response.text();
  let envelope;
  try { envelope = raw ? JSON.parse(raw) : {}; }
  catch { envelope = { message: raw || response.statusText }; }
  logResponse(method, API_ROOT + path, response.status, envelope);
  if (!response.ok || envelope.success === false) {
    const errors = Array.isArray(envelope.errors) ? ` ${envelope.errors.join("; ")}` : "";
    throw new Error(`${response.status}: ${envelope.message || response.statusText}${errors}`);
  }
  return envelope.data;
}

async function searchAll(role, path) {
  const items = [];
  for (let page = 0; ; page++) {
    const result = await api(role, "POST", path, { page, size: 100 });
    items.push(...(result.items || []));
    if (result.last || page + 1 >= result.totalPages) return items;
  }
}

function bind(id, eventName, action) {
  $(id).addEventListener(eventName, async (event) => {
    event.preventDefault();
    try {
      const message = await action(event);
      if (message) feedback(message);
    } catch (error) {
      feedback(error.message || String(error), true);
    }
  });
}

async function login() {
  const role = fieldValue("login-role");
  const path = role === "admin" ? "/auth/admin/login" : "/auth/login";
  const response = await fetch(API_ROOT + path, {
    method: "POST",
    headers: { "Content-Type": "application/json", Accept: "application/json" },
    body: JSON.stringify({ email: fieldValue("login-email"), password: $("login-password").value })
  });
  const envelope = await response.json();
  logResponse("POST", API_ROOT + path, response.status, { message: envelope.message, success: envelope.success });
  if (!response.ok || !envelope.data?.accessToken) throw new Error(envelope.message || `Đăng nhập thất bại (${response.status}).`);
  sessionStorage.setItem(TOKEN_KEYS[role], envelope.data.accessToken);
  $("login-password").value = "";
  refreshAuthState();
  if (role === "admin") await refreshAdmin();
  else await Promise.all([refreshCatalog(), refreshResumes()]);
  return `Đã đăng nhập ${role === "admin" ? "admin" : "ứng viên"}.`;
}

function useToken() {
  const role = fieldValue("login-role");
  const value = fieldValue("manual-token").replace(/^Bearer\s+/i, "");
  if (!value) throw new Error("Chưa nhập access token.");
  sessionStorage.setItem(TOKEN_KEYS[role], value);
  $("manual-token").value = "";
  refreshAuthState();
  return `Đã lưu token ${role === "admin" ? "admin" : "ứng viên"} cho tab này.`;
}

function logoutRole() {
  const role = fieldValue("login-role");
  sessionStorage.removeItem(TOKEN_KEYS[role]);
  refreshAuthState();
  return `Đã xóa token ${role === "admin" ? "admin" : "ứng viên"}.`;
}

function addListRow(container, title, subtitle, onOpen, selected = false) {
  const row = document.createElement("div");
  row.className = `list-row${selected ? " selected" : ""}`;
  const text = document.createElement("span");
  text.textContent = subtitle ? `${title} · ${subtitle}` : title;
  const button = document.createElement("button");
  button.type = "button";
  button.className = "secondary";
  button.textContent = "Chọn";
  button.addEventListener("click", async () => {
    try {
      const message = await onOpen();
      if (message) feedback(message);
    }
    catch (error) { feedback(error.message || String(error), true); }
  });
  row.append(text, button);
  container.append(row);
}

async function refreshCatalog() {
  const [templates, sections] = await Promise.all([
    searchAll("job", "/resume-templates/search"),
    searchAll("job", "/resume-sections/search")
  ]);
  state.templates = templates || [];
  state.sections = sections || [];
  const select = $("template-select");
  const selected = select.value || String($("revision-id").value || "");
  select.replaceChildren(new Option("Mặc định: basic hiện tại", ""));
  for (const item of state.templates) {
    select.add(new Option(`${item.name} (${item.code}, revision ${item.revisionNo})`, String(item.revisionId)));
  }
  if ([...select.options].some((option) => option.value === selected)) select.value = selected;
  $("section-summary").textContent = `Có ${state.sections.length} đầu mục cố định: ${state.sections.map((item) => item.code).join(", ")}.`;
  return `Đã tải ${state.templates.length} template và ${state.sections.length} đầu mục.`;
}

async function refreshResumes() {
  const items = await searchAll("job", "/resumes/search");
  const container = $("resume-list");
  container.replaceChildren();
  if (!items?.length) {
    container.textContent = "Chưa có CV.";
    return "Đã tải danh sách CV trống.";
  }
  for (const item of items) {
    addListRow(container, `#${item.id} ${item.title}`, `v${item.currentVersionNo}${item.primary ? " · CV chính" : ""}`,
      () => openResume(item.id), item.id === state.currentId);
  }
  return `Đã tải ${items.length} CV.`;
}

function currentResumeId() {
  if (!state.currentId) throw new Error("Hãy tạo hoặc mở một CV trước.");
  return state.currentId;
}

function defaultCollections() {
  return Object.fromEntries(COLLECTION_KEYS.map((key) => [key, []]));
}

function applyDetail(detail) {
  state.currentId = detail.id;
  state.currentVersionNo = detail.version.versionNo;
  $("current-resume").textContent = `#${detail.id} · v${detail.version.versionNo}${detail.primary ? " · CV chính" : ""}`;
  $("rename-title").value = detail.title;
  $("create-title").value = detail.title;
  $("base-version").value = detail.version.versionNo;
  $("revision-id").value = detail.version.templateRevisionId;
  $("profile-json").value = JSON.stringify(detail.version.profile || {}, null, 2);
  const collections = Object.fromEntries(COLLECTION_KEYS.map((key) => [key, detail.version[key] || []]));
  $("collections-json").value = JSON.stringify(collections, null, 2);
  const html = detail.version.html ?? detail.version.templateHtml ?? "";
  $("html-editor").value = html;
  $("html-returned").value = html;
  roundtripStatus("html-roundtrip", detail.version.html === null
    ? "Version 1 chưa có HTML snapshot; đang hiển thị HTML template."
    : "Đã tải HTML version từ API; có thể đối chiếu với nội dung đang sửa.");
  const option = [...$("template-select").options].find((item) => Number(item.value) === detail.version.templateRevisionId);
  if (option) $("template-select").value = option.value;
  previewHtml();
}

async function openResume(id) {
  const detail = await api("job", "GET", `/resumes/${id}`);
  applyDetail(detail);
  await refreshVersions();
  await refreshResumes();
  return `Đã mở CV #${id}.`;
}

async function createResume() {
  const selectedRevision = fieldValue("template-select");
  const body = {
    title: fieldValue("create-title"),
    templateRevisionId: selectedRevision ? Number(selectedRevision) : null
  };
  const detail = await api("job", "POST", "/resumes", body);
  applyDetail(detail);
  await Promise.all([refreshResumes(), refreshVersions()]);
  return `Đã tạo CV #${detail.id}, version 1.`;
}

async function renameResume() {
  const id = currentResumeId();
  const detail = await api("job", "PATCH", `/resumes/${id}/title`, { title: fieldValue("rename-title") });
  applyDetail(detail);
  await refreshResumes();
  return "Đã đổi tên CV.";
}

async function setPrimary() {
  const id = currentResumeId();
  const detail = await api("job", "PATCH", `/resumes/${id}/primary`);
  applyDetail(detail);
  await refreshResumes();
  return "Đã đặt CV chính.";
}

async function duplicateResume() {
  const id = currentResumeId();
  const title = window.prompt("Tên bản sao (để trống dùng tên mặc định):", "");
  if (title === null) return;
  const detail = await api("job", "POST", `/resumes/${id}/duplicate`, title.trim() ? { title: title.trim() } : {});
  applyDetail(detail);
  await Promise.all([refreshResumes(), refreshVersions()]);
  return `Đã nhân bản thành CV #${detail.id}.`;
}

async function deleteResume() {
  const id = currentResumeId();
  if (!window.confirm(`Xóa CV #${id}?`)) return;
  await api("job", "DELETE", `/resumes/${id}`);
  state.currentId = null;
  state.currentVersionNo = null;
  $("current-resume").textContent = "Chưa chọn";
  $("version-select").replaceChildren(new Option("Chọn version", ""));
  $("version-info").textContent = "Chưa chọn version.";
  $("base-version").value = "";
  $("revision-id").value = "";
  $("html-editor").value = "";
  $("html-returned").value = "";
  roundtripStatus("html-roundtrip", "Chưa đối chiếu HTML version.");
  $("resume-preview").srcdoc = "";
  await refreshResumes();
  return `Đã xóa CV #${id}.`;
}

async function refreshVersions() {
  const id = currentResumeId();
  const versions = await searchAll("job", `/resumes/${id}/versions/search`);
  const select = $("version-select");
  select.replaceChildren(new Option("Chọn version", ""));
  for (const item of versions || []) {
    select.add(new Option(`Version ${item.versionNo}${item.current ? " (hiện tại)" : ""}${item.restoredFromVersionNo ? ` · khôi phục từ ${item.restoredFromVersionNo}` : ""}`, String(item.versionNo)));
  }
  if (state.currentVersionNo) select.value = String(state.currentVersionNo);
  return `Đã tải ${versions?.length || 0} version.`;
}

async function viewVersion() {
  const id = currentResumeId();
  const versionNo = numberValue("version-select", "Version");
  const version = await api("job", "GET", `/resumes/${id}/versions/${versionNo}`);
  $("version-info").textContent = JSON.stringify({
    versionNo: version.versionNo,
    createdAt: version.createdAt,
    restoredFromVersionNo: version.restoredFromVersionNo,
    templateRevisionId: version.templateRevisionId,
    profile: version.profile,
    itemCounts: Object.fromEntries(COLLECTION_KEYS.map((key) => [key, version[key]?.length || 0]))
  }, null, 2);
  previewHtml(version.html || version.templateHtml || "");
  return `Đang xem version ${versionNo}; nội dung editor hiện tại chưa thay đổi.`;
}

async function restoreVersion() {
  const id = currentResumeId();
  const versionNo = numberValue("version-select", "Version");
  const baseVersionNo = numberValue("base-version", "baseVersionNo");
  if (!window.confirm(`Khôi phục version ${versionNo} thành version mới của CV #${id}?`)) return;
  const detail = await api("job", "POST", `/resumes/${id}/versions/${versionNo}/restore`, { baseVersionNo });
  applyDetail(detail);
  await Promise.all([refreshVersions(), refreshResumes()]);
  return `Đã khôi phục thành version ${detail.version.versionNo}.`;
}

function parseObject(id, label) {
  let value;
  try { value = JSON.parse($(id).value); }
  catch (error) { throw new Error(`${label} không phải JSON hợp lệ: ${error.message}`); }
  if (!value || Array.isArray(value) || typeof value !== "object") throw new Error(`${label} phải là object JSON.`);
  return value;
}

function snapshotPayload() {
  const profile = parseObject("profile-json", "Profile");
  const collections = parseObject("collections-json", "Các danh sách");
  const body = {
    baseVersionNo: numberValue("base-version", "baseVersionNo"),
    templateRevisionId: numberValue("revision-id", "templateRevisionId"),
    html: $("html-editor").value,
    profile
  };
  for (const key of COLLECTION_KEYS) {
    if (collections[key] !== undefined && !Array.isArray(collections[key])) throw new Error(`${key} phải là mảng.`);
    body[key] = collections[key] || [];
  }
  return body;
}

async function saveVersion() {
  const id = currentResumeId();
  const payload = snapshotPayload();
  await api("job", "PUT", `/resumes/${id}`, payload);
  const persisted = await api("job", "GET", `/resumes/${id}`);
  applyDetail(persisted);
  const matches = compareHtml("version", payload.html, persisted.version.html);
  if (!matches) $("html-editor").value = payload.html;
  await Promise.all([refreshVersions(), refreshResumes()]);
  if (!matches) throw new Error(`Đã lưu version ${persisted.version.versionNo}, nhưng HTML đọc lại khác chuỗi đã gửi.`);
  return `Đã lưu version ${persisted.version.versionNo}; HTML đọc lại khớp chính xác.`;
}

async function compareCurrentVersionHtml() {
  const id = currentResumeId();
  const detail = await api("job", "GET", `/resumes/${id}`);
  if (detail.version.html === null) throw new Error("Version 1 chưa có HTML snapshot. Hãy lưu version mới trước.");
  const matches = compareHtml("version", $("html-editor").value, detail.version.html);
  if (!matches) throw new Error("HTML đang sửa khác HTML version hiện tại đã lưu.");
  return "HTML đang sửa khớp chính xác với version hiện tại đã lưu.";
}

function useTemplate() {
  const revisionId = numberValue("template-select", "Template revision");
  const template = state.templates.find((item) => item.revisionId === revisionId);
  if (!template) throw new Error("Template chưa được tải hoặc đã bị tắt.");
  $("revision-id").value = template.revisionId;
  $("html-editor").value = template.templateHtml;
  roundtripStatus("html-roundtrip", "Đã nạp HTML template vào editor; chưa lưu thành version.");
  previewHtml();
  return `Đã nạp HTML của ${template.code} revision ${template.revisionNo}.`;
}

function previewHtml(html = $("html-editor").value) {
  const policy = `<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src data:">`;
  $("resume-preview").srcdoc = policy + html;
  return "Đã cập nhật bản xem trước.";
}

const escapeHtml = (value) => String(value ?? "").replace(/[&<>"']/g, (character) => ({
  "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;"
})[character]);

function htmlField(name, value, tag = "span") {
  return `<${tag} data-field="${name}">${escapeHtml(value)}</${tag}>`;
}

function htmlRows(code, title, repeat, items, fields) {
  if (!items?.length) return "";
  const rows = items.map((item) => `<article data-repeat="${repeat}">${fields.map(([key, tag]) => htmlField(key, item?.[key], tag)).join(" ")}</article>`).join("");
  return `<section data-section-code="${code}"><h2>${title}</h2>${rows}</section>`;
}

function generateHtml() {
  const profile = parseObject("profile-json", "Profile");
  const data = parseObject("collections-json", "Các danh sách");
  for (const key of COLLECTION_KEYS) {
    if (data[key] !== undefined && !Array.isArray(data[key])) throw new Error(`${key} phải là mảng.`);
  }
  const parts = [
    `<section data-section-code="PERSONAL">${htmlField("profile.fullName", profile.fullName, "h1")}${htmlField("profile.headline", profile.headline, "p")}${htmlField("profile.email", profile.email)} ${htmlField("profile.phone", profile.phone)} ${htmlField("profile.locationText", profile.locationText)}</section>`
  ];
  if (profile.summary) parts.push(`<section data-section-code="SUMMARY"><h2>Mục tiêu nghề nghiệp</h2>${htmlField("profile.summary", profile.summary, "p")}</section>`);
  parts.push(htmlRows("EXPERIENCE", "Kinh nghiệm", "experiences", data.experiences, [["companyName", "h3"], ["position", "strong"], ["startDate", "span"], ["endDate", "span"], ["description", "p"]]));
  parts.push(htmlRows("EDUCATION", "Học vấn", "educations", data.educations, [["schoolName", "h3"], ["major", "span"], ["degreeName", "span"], ["description", "p"]]));
  parts.push(htmlRows("SKILL", "Kỹ năng", "skills", data.skills, [["name", "span"]]));
  parts.push(htmlRows("PROJECT", "Dự án", "projects", data.projects, [["name", "h3"], ["role", "span"], ["url", "span"], ["description", "p"]]));
  parts.push(htmlRows("CERTIFICATE", "Chứng chỉ", "certificates", data.certificates, [["name", "h3"], ["issuer", "span"], ["issuedDate", "span"]]));
  parts.push(htmlRows("LANGUAGE", "Ngoại ngữ", "languages", data.languages, [["languageName", "h3"], ["proficiencyText", "span"]]));
  for (const group of data.sectionItems || []) {
    if (!state.sections.some((section) => section.code === group.sectionCode && section.kind === "GENERIC")) {
      throw new Error("sectionCode phải là đầu mục GENERIC cố định. Hãy tải danh mục trước.");
    }
    parts.push(htmlRows(group.sectionCode, group.sectionCode, `sectionItems.${group.sectionCode}`, group.items || [], [["title", "h3"], ["subtitle", "span"], ["description", "p"]]));
  }
  $("html-editor").value = `<div class="cv-page" data-cv-format="1"><style>.cv-page{font:14px Arial,sans-serif;max-width:210mm;padding:16mm;color:#243447}.cv-page h1{font-size:28px;margin:0}.cv-page h2{font-size:17px;border-bottom:1px solid #bbc8d3;padding-bottom:4px}.cv-page article{margin:9px 0}.cv-page p{margin:6px 0}</style>${parts.join("")}</div>`;
  roundtripStatus("html-roundtrip", "Đã tạo HTML trong editor; chưa lưu thành version.");
  previewHtml();
  return "Đã tạo HTML tối giản từ JSON; hãy xem trước rồi lưu version.";
}

async function uploadAvatar() {
  const file = $("avatar-file").files[0];
  if (!file) throw new Error("Hãy chọn ảnh JPG hoặc PNG.");
  const form = new FormData();
  form.append("file", file);
  form.append("type", "resume-avatar");
  const uploaded = await api("job", "POST", "/files/upload", form);
  const profile = parseObject("profile-json", "Profile");
  profile.avatarFileId = uploaded.id;
  $("profile-json").value = JSON.stringify(profile, null, 2);
  return `Đã upload ảnh #${uploaded.id} và gắn vào Profile JSON. Bấm lưu version để sử dụng.`;
}

async function refreshAdmin() {
  const templates = await searchAll("admin", "/admin/resume-templates/search");
  state.adminTemplates = templates || [];
  renderAdminLists();
  return `Đã tải ${state.adminTemplates.length} template.`;
}

function renderAdminLists() {
  const templateList = $("admin-template-list");
  templateList.replaceChildren();
  if (!state.adminTemplates.length) templateList.textContent = "Chưa có template.";
  for (const item of state.adminTemplates) {
    addListRow(templateList, `#${item.id} ${item.name}`, `${item.code} · rev ${item.revisionNo} · ${item.active ? "bật" : "tắt"}`,
      () => selectAdminTemplate(item), Number($("template-id").value) === item.id);
  }
}
function selectAdminTemplate(item) {
  $("template-id").value = item.id;
  $("template-code").value = item.code;
  $("template-code").readOnly = true;
  $("template-name").value = item.name || "";
  $("template-name-en").value = item.nameEn || "";
  $("template-description").value = item.description || "";
  $("template-description-en").value = item.descriptionEn || "";
  $("template-thumbnail").value = item.thumbnailFileId || "";
  $("template-html").value = item.templateHtml || "";
  $("template-returned").value = item.templateHtml || "";
  roundtripStatus("template-roundtrip", "Đã tải HTML template từ API; có thể đối chiếu với nội dung đang sửa.");
  renderAdminLists();
  return `Đang chọn template ${item.code}, revision ${item.revisionNo}.`;
}

function clearTemplate() {
  for (const id of ["template-id", "template-code", "template-name", "template-name-en", "template-description", "template-description-en", "template-thumbnail"]) $(id).value = "";
  $("template-code").readOnly = false;
  $("template-html").value = sampleTemplate();
  $("template-returned").value = "";
  roundtripStatus("template-roundtrip", "Chưa đối chiếu HTML template.");
  renderAdminLists();
  return "Đã xóa form template để tạo mới.";
}

function templateMetadata() {
  return {
    name: fieldValue("template-name"),
    nameEn: fieldValue("template-name-en") || null,
    description: fieldValue("template-description") || null,
    descriptionEn: fieldValue("template-description-en") || null
  };
}

function thumbnailId() {
  return fieldValue("template-thumbnail") ? numberValue("template-thumbnail", "Thumbnail file ID") : null;
}

async function createTemplate() {
  const sentHtml = $("template-html").value;
  const body = {
    code: fieldValue("template-code"),
    ...templateMetadata(),
    active: true,
    templateHtml: sentHtml,
    thumbnailFileId: thumbnailId()
  };
  const item = await api("admin", "POST", "/admin/resume-templates", body);
  await refreshAdmin();
  const stored = state.adminTemplates.find((template) => template.id === item.id);
  if (!stored) throw new Error("Đã tạo template nhưng không tìm thấy khi đọc lại danh mục admin.");
  selectAdminTemplate(stored);
  if (!compareHtml("template", sentHtml, stored.templateHtml)) {
    $("template-html").value = sentHtml;
    throw new Error(`Đã tạo template ${item.code}, nhưng HTML đọc lại khác chuỗi đã gửi.`);
  }
  return `Đã tạo template ${item.code}, revision 1; HTML đọc lại khớp chính xác.`;
}

async function updateTemplate() {
  const id = numberValue("template-id", "Template ID");
  const item = await api("admin", "PUT", `/admin/resume-templates/${id}`, templateMetadata());
  await refreshAdmin();
  selectAdminTemplate(item);
  return `Đã sửa metadata template ${item.code}.`;
}

async function publishTemplate() {
  const id = numberValue("template-id", "Template ID");
  const sentHtml = $("template-html").value;
  const item = await api("admin", "POST", `/admin/resume-templates/${id}/revisions`, {
    templateHtml: sentHtml,
    thumbnailFileId: thumbnailId()
  });
  await refreshAdmin();
  const stored = state.adminTemplates.find((template) => template.id === item.id);
  if (!stored) throw new Error("Đã publish nhưng không tìm thấy template khi đọc lại danh mục admin.");
  selectAdminTemplate(stored);
  if (!compareHtml("template", sentHtml, stored.templateHtml)) {
    $("template-html").value = sentHtml;
    throw new Error(`Đã publish ${item.code}, nhưng HTML đọc lại khác chuỗi đã gửi.`);
  }
  return `Đã publish ${item.code}, revision ${item.revisionNo}; HTML đọc lại khớp chính xác.`;
}

async function compareCurrentTemplateHtml() {
  const id = numberValue("template-id", "Template ID");
  const sentHtml = $("template-html").value;
  await refreshAdmin();
  const stored = state.adminTemplates.find((template) => template.id === id);
  if (!stored) throw new Error("Không tìm thấy template trong danh mục admin.");
  if (!compareHtml("template", sentHtml, stored.templateHtml)) throw new Error("HTML đang sửa khác HTML template đã publish.");
  return "HTML đang sửa khớp chính xác với template đã publish.";
}

async function toggleTemplate() {
  const id = numberValue("template-id", "Template ID");
  const current = state.adminTemplates.find((item) => item.id === id);
  if (!current) throw new Error("Hãy tải lại danh mục admin.");
  const item = await api("admin", "PATCH", `/admin/resume-templates/${id}/active`, { active: !current.active });
  await refreshAdmin();
  selectAdminTemplate(item);
  return `Đã ${item.active ? "bật" : "tắt"} template ${item.code}.`;
}

function sampleTemplate() {
  return `<div class="cv-page" data-cv-format="1"><style>.cv-page{font:14px Arial,sans-serif;padding:14mm;color:#223344}.cv-page h1{font-size:28px}.cv-page h2{border-bottom:1px solid #99aabb}</style><section data-section-code="PERSONAL"><h1 data-field="profile.fullName"></h1><p data-field="profile.headline"></p></section><section data-section-code="SUMMARY"><div data-field="profile.summary"></div></section><section data-section-code="EXPERIENCE"><article data-repeat="experiences"><strong data-field="companyName"></strong> <span data-field="position"></span></article></section></div>`;
}

function init() {
  $("profile-json").value = JSON.stringify({ fullName: "Nguyễn Văn A", headline: "Backend Developer", email: "a@example.com", phone: "0900000000", summary: "" }, null, 2);
  $("collections-json").value = JSON.stringify(defaultCollections(), null, 2);
  $("template-html").value = sampleTemplate();
  refreshAuthState();
  bind("login-form", "submit", login);
  bind("use-token", "click", useToken);
  bind("logout-role", "click", logoutRole);
  bind("load-catalog", "click", refreshCatalog);
  bind("refresh-resumes", "click", refreshResumes);
  bind("create-resume", "click", createResume);
  bind("open-resume-id-button", "click", () => openResume(numberValue("open-resume-id", "Resume ID")));
  bind("rename-resume", "click", renameResume);
  bind("primary-resume", "click", setPrimary);
  bind("duplicate-resume", "click", duplicateResume);
  bind("delete-resume", "click", deleteResume);
  bind("refresh-versions", "click", refreshVersions);
  bind("view-version", "click", viewVersion);
  bind("restore-version", "click", restoreVersion);
  bind("use-template", "click", useTemplate);
  bind("generate-html", "click", generateHtml);
  bind("preview-html", "click", () => previewHtml());
  bind("save-version", "click", saveVersion);
  bind("compare-version-html", "click", compareCurrentVersionHtml);
  bind("upload-avatar", "click", uploadAvatar);
  bind("refresh-admin", "click", refreshAdmin);
  bind("create-template", "click", createTemplate);
  bind("update-template", "click", updateTemplate);
  bind("publish-template", "click", publishTemplate);
  bind("compare-template-html", "click", compareCurrentTemplateHtml);
  bind("toggle-template", "click", toggleTemplate);
  bind("clear-template", "click", clearTemplate);
  $("html-editor").addEventListener("input", () => roundtripStatus("html-roundtrip", "HTML đang sửa chưa được đối chiếu với version đã lưu."));
  $("template-html").addEventListener("input", () => roundtripStatus("template-roundtrip", "HTML template đang sửa chưa được đối chiếu với revision đã publish."));
  bind("clear-log", "click", () => { $("api-log").textContent = "Chưa có request."; return "Đã xóa nhật ký API trên trang."; });
}

init();
