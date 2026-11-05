// Reference-led CV templates. The structure and builder metadata are shared;
// a style variant never changes the data-section-code/data-repeat/data-field map.
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { distinctLayouts } from './resume-template-layouts.mjs';

const root = dirname(dirname(fileURLToPath(import.meta.url)));
const folder = join(root, 'docs', 'cv-templates');
const layout = JSON.parse(readFileSync(join(folder, 'builder-layout.json'), 'utf8'));
const structure = readFileSync(join(folder, 'builder-content.html'), 'utf8').trimEnd();

const sectionTags = [...structure.matchAll(/<(?:header|section)\b[^>]*data-section-code="([^"]+)"[^>]*>/g)];
const enabled = layout.sections.filter(section => section.enabled);
if (JSON.stringify(sectionTags.map(tag => tag[1])) !== JSON.stringify(enabled.map(section => section.code))) {
  throw new Error('Builder section order differs from HTML structure');
}
const repeats = { EDUCATION: 'educations', SKILL: 'skills', CERTIFICATE: 'certificates', LANGUAGE: 'languages', EXPERIENCE: 'experiences', PROJECT: 'projects' };
for (let index = 0; index < sectionTags.length; index++) {
  const section = enabled[index];
  const segment = structure.slice(sectionTags[index].index, sectionTags[index + 1]?.index ?? structure.length);
  const fields = [...segment.matchAll(/data-field="([^"]+)"/g)].map(match => match[1].replace(/^profile\./, ''));
  if (JSON.stringify(fields) !== JSON.stringify(section.fields)) throw new Error(`Builder fields differ in ${section.code}`);
  const repeat = repeats[section.code] ?? (['INTEREST', 'AWARD', 'ADDITIONAL_INFO', 'ACTIVITY'].includes(section.code) ? `sectionItems.${section.code}` : null);
  const actual = [...segment.matchAll(/data-repeat="([^"]+)"/g)].map(match => match[1]);
  if (JSON.stringify(actual) !== JSON.stringify(repeat ? [repeat] : [])) throw new Error(`Builder repeat differs in ${section.code}`);
}

const examples = {
  PERSONAL: { 'profile.fullName': 'Nguyễn Tùng Dương', 'profile.headline': 'Product Designer', 'profile.email': 'duong.nguyen@email.com', 'profile.phone': '090 668 5588', 'profile.locationText': 'Thanh Xuân, Hà Nội' },
  EDUCATION: { schoolName: 'Đại học Kiến trúc Hà Nội', major: 'Thiết kế đồ họa · Tốt nghiệp Xuất sắc', endDate: '2019' },
  SKILL: { name: 'Figma · Photoshop · Illustrator' },
  CERTIFICATE: { name: 'Design Thinking', issuer: 'IBM / IDEO', issuedDate: '2022' },
  LANGUAGE: { languageName: 'Tiếng Anh', proficiencyText: 'Làm việc chuyên nghiệp', certificateName: 'IELTS 7.5' },
  INTEREST: { title: 'Nhiếp ảnh', subtitle: 'Chân dung & du lịch', startDate: '2020' },
  AWARD: { title: 'Creative Challengers', subtitle: 'Quán quân Mobile UI/UX', startDate: '2023' },
  ADDITIONAL_INFO: { title: 'Portfolio', subtitle: 'behance.net/duongnguyen', startDate: 'Cập nhật 2026' },
  SUMMARY: { 'profile.summary': 'Hơn 6 năm kinh nghiệm trong lĩnh vực Graphic và UI/UX Design, tham gia thiết kế sản phẩm số cho nhiều nhóm người dùng. Tôi kết hợp nghiên cứu, tư duy hình ảnh và làm việc cùng đội ngũ kỹ thuật để tạo ra trải nghiệm nhất quán, dễ sử dụng. Mục tiêu của tôi là dẫn dắt thiết kế sản phẩm có tác động rõ ràng đến người dùng và doanh nghiệp.' },
  EXPERIENCE: { companyName: 'Công ty Cổ phần NDS', startDate: '04/2021 — nay', position: 'Senior Product Designer', description: '• Nghiên cứu hành vi người dùng và đối thủ cạnh tranh cho nền tảng phục vụ hơn 500.000 người dùng.\n• Xây dựng wireframe, prototype và journey map cho website và ứng dụng di động.\n• Triển khai A/B testing, phân tích dữ liệu và tối ưu UI/UX; tăng 20% tỷ lệ chuyển đổi.\n• Thiết lập design system, chuẩn hóa thành phần giao diện và thư viện mẫu dùng chung.\n• Phối hợp với đội phát triển để kiểm tra chất lượng trải nghiệm trên desktop và mobile.\n• Hướng dẫn 5 thành viên mới và tổ chức các buổi đánh giá thiết kế định kỳ.' },
  PROJECT: { name: 'Nền tảng tuyển dụng thông minh', role: 'Product Design Lead', description: 'Thiết kế hành trình ứng tuyển và hệ thống quản trị đa vai trò. Tái cấu trúc luồng tạo hồ sơ, giúp người dùng hoàn tất các bước quan trọng nhanh hơn.' },
  ACTIVITY: { title: 'Product & UX Vietnam', startDate: '2022 — nay', subtitle: 'Mentor và thành viên cộng đồng thiết kế sản phẩm' },
};

let currentSection;
let populated = 0;
const content = structure.replace(/(<(?:header|section)\b[^>]*data-section-code="([^"]+)"[^>]*>)|(<([a-z][\w-]*)\b[^>]*data-field="([^"]+)"[^>]*>)(<\/\4>)/g,
  (whole, marker, code, open, tag, field, close) => {
    if (marker) { currentSection = code; return whole; }
    const value = examples[currentSection]?.[field];
    if (value === undefined) throw new Error(`Missing preview value for ${currentSection}.${field}`);
    populated++;
    return `${open}${value}${close}`;
  });
if (populated !== 35) throw new Error(`Expected 35 populated fields, got ${populated}`);

const blockMatches = [...content.matchAll(/<(header|section)\b[^>]*data-section-code="([^"]+)"[^>]*>[\s\S]*?<\/\1>/g)];
const blocks = Object.fromEntries(blockMatches.map(match => [match[2], match[0]]));
if (Object.keys(blocks).length !== 12) throw new Error('Expected twelve distinct section blocks');

const common = `
.cv-page{--accent:#8b4513;--accent-dark:#6e3a14;--tint:#e8d8cf;--soft:#f7f1ed;--ink:#242424;--muted:#555;box-sizing:border-box;position:relative;width:210mm;min-height:297mm;margin:0 auto;background:#fff;color:var(--ink);font:12.8px/1.56 'Be Vietnam Pro','Segoe UI',Arial,sans-serif;-webkit-print-color-adjust:exact;print-color-adjust:exact}
.cv-page *{box-sizing:border-box}.cv-page p{margin:0}.cv-page .cv-cols{display:grid;grid-template-columns:34% 66%;min-height:297mm}.cv-page .cv-side{min-width:0;border-right:2px solid var(--tint);padding-bottom:12mm}.cv-page .cv-main{min-width:0;padding:143px 0 12mm}.cv-page .photo-wrap{height:304px;background:var(--tint);padding:22px 0 22px 30px}.cv-page .cv-photo{width:200px;height:236px;background:var(--soft);border:7px solid #fff;overflow:hidden;display:flex;align-items:center;justify-content:center}.cv-page .cv-photo img{display:none;width:100%;height:100%;object-fit:cover}.cv-page .cv-photo img[src]{display:block}.cv-page .cv-photo img[src]+.photo-placeholder{display:none}.cv-page .photo-placeholder{font-size:14px;font-weight:700;letter-spacing:.16em;color:var(--accent);opacity:.45}
.cv-page .identity{position:absolute;left:34%;top:0;right:0;height:143px;background:var(--tint);padding:25px 30px 16px;display:flex;flex-direction:column;justify-content:center}.cv-page h1{font-size:30px;line-height:1.2;letter-spacing:-.025em;margin:0;color:var(--accent-dark);font-weight:700}.cv-page .headline{color:var(--accent);font-size:18px;font-weight:600;margin-top:10px}.cv-page .contact{list-style:none;padding:20px 18px 2px 30px;margin:0}.cv-page .contact li{display:flex;align-items:center;gap:10px;margin:0 0 11px;overflow-wrap:anywhere;font-size:11.8px}.cv-page .contact li:has([data-field]:empty){display:none}.cv-page .ic{flex:0 0 22px;width:22px;height:22px;border:1.5px solid var(--accent);border-radius:50%;color:var(--accent);display:flex;align-items:center;justify-content:center;font:700 13px/1 Arial,sans-serif}
.cv-page .ic svg{width:11px;height:11px;fill:currentColor}
.cv-page section{margin:0}.cv-page .cv-side section{margin:17px 18px 0}.cv-page .cv-side h2{background:var(--tint);color:var(--accent-dark);font-size:16px;line-height:1.35;padding:7px 16px;margin:0 0 11px;font-weight:700}.cv-page .cv-side article,.cv-page .cv-side .tags{margin:0 7px 0 7px}.cv-page .cv-side article{margin-bottom:11px;break-inside:avoid}.cv-page .cv-side article:last-child{margin-bottom:0}.cv-page .cv-side strong{display:block;font-size:12.3px;font-weight:700;line-height:1.4}.cv-page .cv-side .row{display:block}.cv-page .cv-side .sub{font-size:11.5px;color:var(--ink);line-height:1.5;margin:2px 0}.cv-page .cv-side .when{font-size:11px;color:var(--muted)}.cv-page .tags{display:block}.cv-page .tags span{display:block;font-size:11.7px;line-height:1.5;padding-left:12px;position:relative}.cv-page .tags span:before{content:'•';position:absolute;left:0;color:var(--accent)}
.cv-page .cv-main section{padding:0 30px;margin:25px 0 0}.cv-page .cv-main section:first-child{margin-top:24px}.cv-page .cv-main h2{font-size:17.5px;line-height:1.35;font-weight:700;margin:0 0 10px;color:var(--ink)}.cv-page .cv-main article{margin:0 0 19px;break-inside:avoid}.cv-page .cv-main article:last-child{margin-bottom:0}.cv-page .cv-main [data-field='profile.summary']{color:var(--muted);text-align:justify;line-height:1.67}.cv-page .company-line{display:flex;align-items:baseline;flex-wrap:wrap;gap:4px;font-size:12px;margin-bottom:6px}.cv-page .company-line strong{font-weight:700}.cv-page .company-line .when{font-weight:600}.cv-page .company-line .when:before{content:' ('}.cv-page .company-line .when:after{content:')'}.cv-page .job-title{font-size:12px;font-weight:700;margin-bottom:5px}.cv-page [data-field='description']{color:var(--muted);white-space:pre-line;text-align:justify;line-height:1.62}.cv-page .cv-main .row{display:flex;justify-content:space-between;gap:12px;align-items:baseline}.cv-page .cv-main .row strong{font-size:12.5px}.cv-page .cv-main .row .when{font-size:11px;white-space:nowrap;color:var(--muted)}.cv-page .cv-main .sub{font-size:11.7px;color:var(--muted);margin:3px 0}
.cv-page [data-field]:empty{display:none}@media(max-width:700px){.cv-page{width:100%;min-height:0}.cv-page .cv-cols{display:block;min-height:0}.cv-page .cv-side{border-right:0}.cv-page .identity{left:34%;padding:16px}.cv-page .cv-main{padding-top:0}.cv-page .photo-wrap{height:250px}.cv-page .cv-photo{width:170px;height:205px}.cv-page .contact{padding-top:16px}}@media print{@page{size:A4;margin:0}.cv-page{margin:0}.cv-page .cv-cols{min-height:297mm}.cv-page article{break-inside:avoid;page-break-inside:avoid}}
`;

const themes = [
  {
    code: 'heritage-brown', className: 'cv-heritage-brown', accent: '#8B4513',
    sidePosition: 'left', sideWidth: 34,
    sideCodes: ['PERSONAL','EDUCATION','SKILL','CERTIFICATE','LANGUAGE','INTEREST','AWARD','ADDITIONAL_INFO'],
    body: content,
    css: common + `.cv-heritage-brown{--accent:#8b4513;--accent-dark:#763c13;--tint:#e8d8cf;--soft:#f3e9e3}.cv-heritage-brown .cv-photo{border:0;border-bottom:7px solid #fff}.cv-heritage-brown .cv-main h2{font-family:Georgia,'Times New Roman',serif;font-size:18px}`
  },
  ...distinctLayouts(blocks),
];

const markerPattern = /data-(?:section-code|repeat|field)="[^"]+"/g;
const expectedMarkers = [...structure.matchAll(markerPattern)].map(match => match[0]).sort();
for (const theme of themes) {
  const body = theme.body;
  const codes = [...body.matchAll(/data-section-code="([^"]+)"/g)].map(match => match[1]);
  const sideCodes = new Set(theme.sideCodes ?? (theme.code === 'modern-graphite'
    ? ['PERSONAL','SKILL','CERTIFICATE','LANGUAGE','AWARD','INTEREST','ADDITIONAL_INFO']
    : ['EDUCATION','SKILL','CERTIFICATE','LANGUAGE','AWARD','INTEREST','ADDITIONAL_INFO']));
  const sections = codes.map(code => ({ ...layout.sections.find(section => section.code === code), zone: sideCodes.has(code) ? 'side' : 'main' }));
  if (sections.some(section => !section.code) || new Set(codes).size !== 12) throw new Error(`Invalid section composition in ${theme.code}`);
  sections.push(layout.sections.find(section => section.code === 'REFERENCE'));
  const metadata = { ...layout, accentColor: theme.accent, sidePosition: theme.sidePosition, sideWidth: theme.sideWidth, sections };
  const comment = Buffer.from(JSON.stringify(metadata), 'utf8').toString('base64');
  const html = `<div class="cv-page ${theme.className}" data-cv-format="1">\n  <!--cv-builder:${comment}-->\n  <style>\n${theme.css}\n  </style>\n${body}\n</div>\n`;
  const markers = [...body.matchAll(markerPattern)].map(match => match[0]).sort();
  if (JSON.stringify(markers) !== JSON.stringify(expectedMarkers)) throw new Error(`Marker contract changed in ${theme.code}`);
  writeFileSync(join(folder, `${theme.code}.html`), html, 'utf8');
  process.stdout.write(`${theme.code}.html\n`);
}
