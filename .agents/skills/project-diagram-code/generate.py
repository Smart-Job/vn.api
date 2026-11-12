#!/usr/bin/env python3
"""Generate PlantUML and draw.io XML from a source-backed use case model."""

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def require(ok, message):
    if not ok:
        raise ValueError(message)


def validate(model, root):
    require(isinstance(model, dict), "Model must be a JSON object")
    require(re.fullmatch(r"[a-z0-9][a-z0-9-]*", model.get("slug", "")), "Invalid slug")
    require(isinstance(model.get("title"), str) and model["title"].strip(), "Missing title")
    require(model.get("layout", "standard") in ("standard", "wide"), "Invalid layout")
    require(model.get("auth_style", "flow") in ("flow", "precondition", "role_hub"), "Invalid auth style")
    actors, cases = model.get("actors"), model.get("usecases")
    require(isinstance(actors, list) and actors, "actors must be a nonempty list")
    require(isinstance(cases, list) and cases, "usecases must be a nonempty list")
    ids, sides, actor_labels = set(), {}, set()
    for actor in actors:
        aid = actor.get("id", "")
        require(re.fullmatch(r"[A-Za-z][A-Za-z0-9_]*", aid), f"Invalid actor id: {aid}")
        require(aid not in ids, f"Duplicate id: {aid}")
        require(actor.get("side") in ("left", "right"), f"Invalid side for {aid}")
        require(isinstance(actor.get("label"), str) and actor["label"].strip(), f"Missing actor label: {aid}")
        require(not re.search(r"\((primary|secondary)\)\s*$", actor["label"], re.IGNORECASE),
                f"Actor label must not contain a role suffix: {actor['label']}")
        label_key = actor["label"].strip().casefold()
        require(label_key not in actor_labels, f"Duplicate actor label: {actor['label']}")
        actor_labels.add(label_key)
        if "y" in actor:
            require(type(actor["y"]) is int and actor["y"] >= 0, f"Invalid y for {aid}")
        ids.add(aid)
        sides[aid] = actor["side"]
    case_ids = set()
    for case in cases:
        cid = case.get("id", "")
        require(re.fullmatch(r"[A-Za-z][A-Za-z0-9_]*", cid), f"Invalid use case id: {cid}")
        require(cid not in ids, f"Duplicate id: {cid}")
        ids.add(cid)
        case_ids.add(cid)
        require(isinstance(case.get("label"), str) and case["label"].strip(), f"Missing label: {cid}")
        require(case.get("layout_side", "left") in ("left", "right"), f"Invalid layout side: {cid}")
        require(isinstance(case.get("precondition", ""), str), f"Invalid precondition: {cid}")
        associated = case.get("actors")
        require(isinstance(associated, list), f"Invalid actors: {cid}")
        require(len(associated) == len(set(associated)), f"Duplicate actor in {cid}")
        for aid in associated:
            require(aid in sides, f"Unknown actor {aid} in {cid}")
        check_evidence(case.get("evidence"), root, cid)
    relations = model.get("relations", [])
    require(isinstance(relations, list), "relations must be a list")
    for relation in relations:
        require(relation.get("kind") in ("include", "extend"), "Invalid relation kind")
        require(relation.get("from") in case_ids and relation.get("to") in case_ids,
                "Relation endpoints must be use cases")
        require(relation["from"] != relation["to"], "Self relation is invalid")
        check_evidence(relation.get("evidence"), root,
                       f'{relation["from"]} {relation["kind"]} {relation["to"]}')
    cases_by_id = {case["id"]: case for case in cases}
    for case in cases:
        if case["actors"]:
            continue
        connected = any(
            (relation["from"] == case["id"] and cases_by_id[relation["to"]]["actors"])
            or (relation["to"] == case["id"] and cases_by_id[relation["from"]]["actors"])
            for relation in relations
        )
        require(connected, f'Use case without actor or parent relationship: {case["id"]}')
    return sides


def check_evidence(evidence, root, description):
    require(isinstance(evidence, list) and evidence, f"Missing evidence: {description}")
    for item in evidence:
        require(isinstance(item, dict), f"Invalid evidence: {description}")
        relative, needle = item.get("path"), item.get("find")
        require(isinstance(relative, str) and relative, f"Missing evidence path: {description}")
        require(isinstance(needle, str) and needle, f"Missing evidence text: {description}")
        source = (root / relative).resolve()
        require(source.is_relative_to(root) and source.is_file(), f"Invalid source: {relative}")
        require(needle in source.read_text(encoding="utf-8"),
                f"Source text missing for {description}: {relative}: {needle}")


def quote(label):
    return '"' + label.replace("\\", "\\\\").replace('"', '\\"') + '"'


def plantuml(model, sides):
    lines = ["@startuml", "left to right direction", "skinparam shadowing false",
             "skinparam defaultFontName Arial", "skinparam usecaseBackgroundColor #E8F1FC",
             "skinparam usecaseBorderColor #3468A0"]
    for actor in model["actors"]:
        lines.append(f'actor {quote(actor["label"])} as {actor["id"]}')
    lines.append(f'rectangle {quote(model["title"])} {{')
    for case in model["usecases"]:
        lines.append(f'  usecase {quote(case["label"])} as {case["id"]}')
    lines.append("}")
    for case in model["usecases"]:
        for aid in case["actors"]:
            lines.append(f'{aid} -- {case["id"]}' if sides[aid] == "left"
                         else f'{case["id"]} -- {aid}')
    for relation in model.get("relations", []):
        lines.append(f'{relation["from"]} ..> {relation["to"]} : <<{relation["kind"]}>>')
    return "\n".join(lines + ["@enduml", ""])


def vp_topic(model):
    relations = model.get("relations", [])
    lines = [
        f'Vẽ một UML use case diagram tổng quan cho hệ thống "{model["title"]}".',
        f'Chỉ dùng đúng {len(model["actors"])} actor và {len(model["usecases"])} use case dưới đây; giữ nguyên nhãn tiếng Việt và mỗi actor xuất hiện đúng một lần.',
        "Tên actor chỉ gồm đúng phần chữ trong danh sách, không có hậu tố trong ngoặc.",
        "Các actor: " + "; ".join(actor["label"] for actor in model["actors"]) + ".",
        "Các use case:",
    ]
    labels = {case["id"]: case["label"] for case in model["usecases"]}
    actor_labels = {actor["id"]: actor["label"] for actor in model["actors"]}
    for case in model["usecases"]:
        lines.append(f'- {case["label"]}.')
    lines.append("Liên kết actor với use case:")
    for actor in model["actors"]:
        connected = [case["label"] for case in model["usecases"] if actor["id"] in case["actors"]]
        if connected:
            lines.append(f'- {actor_labels[actor["id"]]}: ' + "; ".join(connected) + ".")
    if relations:
        lines.append("Quan hệ UML giữa các use case:")
        for relation in relations:
            lines.append(f'- {labels[relation["from"]]} {relation["kind"].capitalize()} {labels[relation["to"]]}.')
        relation_kinds = {relation["kind"] for relation in relations}
        lines.extend([
            ("Chỉ vẽ các quan hệ Extend được liệt kê; không tạo quan hệ Include nào. "
             "Dùng connector UML Extend gốc của Visual Paradigm và để trống trường Name."
             if relation_kinds == {"extend"} else
             "Dùng connector UML Include/Extend gốc của Visual Paradigm cho từng quan hệ; để trống trường Name của connector."),
            "Mỗi quan hệ chỉ có một nhãn stereotype do Visual Paradigm tự hiển thị; không thêm nhãn văn bản thứ hai.",
        ])
    else:
        lines.extend([
            "Đây là sơ đồ tổng quan theo mục tiêu người dùng. Không tạo quan hệ Include, Extend, generalization hoặc extension point.",
            "Chỉ tạo đường Association giữa actor và use case được liệt kê; các bước kiểm tra, chọn CV, xác minh email, đăng xuất, đổi mật khẩu và tính báo giá nằm trong các use case tổng quát tương ứng.",
        ])
    role_logins = {"candidate_login", "employer_login", "admin_login"}
    if role_logins.issubset(labels) and model.get("auth_style") == "role_hub":
        lines.extend([
            "Bố cục phải giống sơ đồ tham khảo: MỘT khung hệ thống màu xanh, các actor ở ngoài hai bên, các oval nằm rải theo nhiều hàng bên trong. Không tạo khung lồng, package, swimlane, note hoặc vùng màu thứ hai.",
            "Vẽ ba oval Đăng nhập LỚN như mẫu, mỗi oval có tiêu đề và phần 'extension points' NẰM BÊN TRONG oval. Không biến phần extension points thành khung chữ nhật hay oval riêng.",
            "Oval Quản trị viên đăng nhập ở trên trái; extension points: Tài khoản; Kiểm duyệt; Người dùng; Gói và giao dịch; Hỗ trợ; Thống kê.",
            "Oval Người tìm việc đăng nhập ở giữa trái; extension points: Đăng ký và xác minh; Tìm việc; CV; Ứng tuyển; Phỏng vấn; Trao đổi; Hỗ trợ.",
            "Oval Nhà tuyển dụng đăng nhập ở giữa phải; extension points: Đăng ký và xác minh; Công ty; Tin tuyển dụng; Ứng viên; Phỏng vấn; Gói dịch vụ; Thống kê.",
            "Mỗi actor người có ĐÚNG MỘT đường Association nét liền: Người tìm việc tới Người tìm việc đăng nhập; Nhà tuyển dụng tới Nhà tuyển dụng đăng nhập; Quản trị viên tới Quản trị viên đăng nhập. Không thêm Association nào khác từ ba actor này.",
            "Đặt các oval chức năng NHỎ xung quanh oval đăng nhập của vai trò, phân thành ít nhất bốn hàng. Không xếp toàn bộ use case trên một hàng ngang dài.",
            "Mỗi oval chức năng nhỏ nối bằng đúng một đường Extend nét đứt hướng VÀO oval đăng nhập của vai trò; không nối thẳng tới actor người. Các tên chức năng trong extension points chỉ là tên điểm mở rộng, không phải các use case bị nhân bản.",
            "Đăng nhập bằng Google ở cạnh Người tìm việc đăng nhập; Google Identity nối tới oval Đăng nhập bằng Google; oval này Extend về Người tìm việc đăng nhập.",
            "Đặt Quản trị viên bên trái phía trên, Người tìm việc bên trái chính giữa, Nhà tuyển dụng bên phải chính giữa. Đặt các actor hệ thống gần chức năng mà họ tham gia.",
            "Chiều rộng khung hệ thống khoảng gấp đôi chiều cao; chia các oval thành nhiều hàng để sơ đồ gọn. Đường nối ngắn, gấp khúc vuông góc, hạn chế giao cắt.",
            "Không thêm actor cha, quan hệ kế thừa, oval nhập email hay nhập mật khẩu.",
        ])
    elif role_logins.issubset(labels) and model.get("auth_style") == "precondition":
        lines.extend([
            "Chỉ vẽ đúng MỘT khung chữ nhật lớn có nhãn tên hệ thống. Mọi use case nằm trực tiếp trong khung đó, không lồng thêm khung chữ nhật nào.",
            "Không tạo Package, Group, Swimlane, Frame, container, vùng màu, dải tiêu đề hoặc hộp mang tên chức năng của một vai trò.",
            "Sắp các oval của Người tìm việc gần nhau ở phía trái; Nhà tuyển dụng gần nhau ở phía phải; Quản trị viên gần nhau ở phía dưới. Đây chỉ là vị trí trên cùng nền xanh, không có đường viền phân vùng.",
            "Đặt mỗi actor ở ngoài sát cạnh khung hệ thống, ngang hàng với các oval của vai trò mình để đường Association ngắn.",
            "Giữ ba oval đăng nhập riêng theo vai trò. Đăng nhập là một use case độc lập; không phải use case được thực hiện lại mỗi khi dùng chức năng đã bảo vệ.",
            "Nối actor với các use case ghi trong danh sách Association, đúng một đường cho mỗi cặp. Đây là các mục tiêu mà actor trực tiếp thực hiện.",
            "Không vẽ Include hoặc Extend từ các chức năng nghiệp vụ về Đăng nhập. Chức năng cần xác thực có tiền điều kiện: đã đăng nhập đúng vai trò.",
            "Không vẽ Note hoặc hộp ghi chú; tiền điều kiện đăng nhập chỉ nằm trong mô tả use case, không thành hình riêng trên sơ đồ.",
            "Những chức năng cùng loại đã được tách theo vai trò: quản lý tài khoản, đăng xuất, phỏng vấn, trao đổi tuyển dụng và hỗ trợ. Không nhập chúng trở lại thành một oval dùng chung.",
            "Đăng nhập bằng Google nối trực tiếp với Người tìm việc và Google Identity; riêng use case này Extend Người tìm việc đăng nhập như danh sách quan hệ.",
            "Không thêm actor cha Người dùng hoặc quan hệ Generalization/kế thừa. Không thêm use case điền email hay mật khẩu.",
        ])
    elif role_logins.issubset(labels):
        lines.extend([
            "Chia hệ thống thành ba cụm: Người tìm việc, Nhà tuyển dụng, Quản trị viên. Ở đầu mỗi cụm đặt đúng một oval đăng nhập riêng mang tên vai trò tương ứng.",
            "Mỗi actor người nối với oval đăng nhập của chính mình. Không tạo thêm oval Đăng nhập chung, không nhân đôi actor.",
            "Mỗi chức năng cần xác thực chỉ nối bằng quan hệ đã liệt kê tới oval đăng nhập của vai trò; không nối thẳng actor người tới các chức năng đó.",
            "Các chức năng công khai là ngoại lệ và có thể nối trực tiếp actor theo danh sách Association ở trên.",
            "Những chức năng cùng loại đã được tách theo vai trò, ví dụ quản lý tài khoản, đăng xuất, phỏng vấn, trao đổi tuyển dụng và hỗ trợ. Đặt từng use case trong cụm vai trò tương ứng; không nhập chúng trở lại thành một oval dùng chung.",
            "Không thêm actor cha Người dùng hoặc quan hệ Generalization/kế thừa.",
            "Đăng nhập bằng Google phải nối trực tiếp với Người tìm việc và Google Identity, đồng thời có đúng một quan hệ Extend hướng vào Người tìm việc đăng nhập. Không để oval này đứng riêng chỉ nối với Google Identity.",
            "Không tách các thao tác điền biểu mẫu thành use case riêng; chúng thuộc luồng bên trong đăng nhập.",
            "Xếp các chức năng của mỗi vai trò tỏa xung quanh oval đăng nhập của vai trò đó; giữ các đường ngắn, không chồng nhãn.",
            "Không tự sinh các Association khác với danh sách trên; mỗi cặp actor-use case trong danh sách chỉ có một đường.",
        ])
    elif "login" in labels:
        lines.extend([
            "Đặt use case Đăng nhập ở vị trí trung tâm phía trên, nhìn thấy rõ; nối trực tiếp Người tìm việc, Nhà tuyển dụng và Quản trị viên với nó.",
            "Đăng nhập phải là một hình oval riêng, không được bỏ qua hoặc gộp vào Quản lý tài khoản.",
            "Các chức năng nghiệp vụ cần phiên đăng nhập hợp lệ. Chỉ vẽ các đường Include được liệt kê để sơ đồ tổng quan không bị rối; các chức năng khác có cùng tiền điều kiện đã đăng nhập.",
            "Đường Extend của Đăng nhập bằng Google hướng vào Đăng nhập. Không dùng Extend để thể hiện việc chuyển từ màn hình đăng nhập sang các chức năng nghiệp vụ.",
        ])
    if model.get("auth_style") in ("precondition", "role_hub"):
        lines.extend([
            "Đặt các actor hệ thống ở ngoài gần oval liên quan. Ưu tiên đường nối ngắn, gấp khúc vuông góc và hạn chế giao cắt.",
            "Không thêm bất kỳ hình, đường nối hoặc nhãn nào ngoài danh sách trên.",
            "",
        ])
    else:
        lines.extend([
            "Bố trí Người tìm việc bên trái, Nhà tuyển dụng bên phải, Quản trị viên ở góc phải dưới.",
            "Đặt mỗi actor hệ thống ngoài gần use case mà nó tham gia. Xếp các use case thành cụm theo actor, ưu tiên đường nối ngắn và hạn chế giao cắt.",
            "Không tạo thêm đường nối ngoài danh sách trên.",
            "",
        ])
    return "\n".join(lines)


def vertex(parent, ident, label, style, x, y, width, height):
    cell = ET.SubElement(parent, "mxCell", {"id": ident, "value": label,
                                            "style": style, "vertex": "1", "parent": "1"})
    ET.SubElement(cell, "mxGeometry", {"x": str(x), "y": str(y),
                                       "width": str(width), "height": str(height), "as": "geometry"})


def edge(parent, ident, source, target, style, label=""):
    cell = ET.SubElement(parent, "mxCell", {"id": ident, "value": label, "style": style,
                                            "edge": "1", "parent": "1", "source": source,
                                            "target": target})
    ET.SubElement(cell, "mxGeometry", {"relative": "1", "as": "geometry"})


def drawio(model, sides):
    wide = model.get("layout") == "wide"
    cases_by_id = {case["id"]: case for case in model["usecases"]}

    def case_side(case):
        if "layout_side" in case:
            return case["layout_side"]
        if case["actors"]:
            return sides[case["actors"][0]]
        for relation in model.get("relations", []):
            other_id = (relation["to"] if relation["from"] == case["id"] else
                        relation["from"] if relation["to"] == case["id"] else None)
            if other_id and cases_by_id[other_id]["actors"]:
                return sides[cases_by_id[other_id]["actors"][0]]
        raise ValueError(f'Cannot place use case: {case["id"]}')

    counts = {"left": 0, "right": 0}
    for case in model["usecases"]:
        counts[case_side(case)] += 1
    dense = wide and max(counts.values()) > 14
    step = 70 if dense else (82 if wide else 94)
    page_width = 2000 if dense else (1800 if wide else 1500)
    system_width = 1400 if dense else (1180 if wide else 940)
    oval_width = 575 if dense else (500 if wide else 405)
    right_oval_x = 1000 if dense else (875 if wide else 725)
    right_actor_x = 1790 if dense else (1580 if wide else 1275)
    height = max(590, 85 + step * max(counts.values()))
    mxfile = ET.Element("mxfile", {"host": "app.diagrams.net", "type": "device"})
    diagram = ET.SubElement(mxfile, "diagram", {"id": model["slug"], "name": model["title"]})
    graph = ET.SubElement(diagram, "mxGraphModel", {
        "dx": "1400", "dy": "900", "grid": "1", "gridSize": "10", "guides": "1",
        "tooltips": "1", "connect": "1", "arrows": "1", "fold": "1",
        "page": "1", "pageScale": "1", "pageWidth": str(page_width),
        "pageHeight": str(height + 120), "math": "0", "shadow": "0"})
    root = ET.SubElement(graph, "root")
    ET.SubElement(root, "mxCell", {"id": "0"})
    ET.SubElement(root, "mxCell", {"id": "1", "parent": "0"})
    vertex(root, "system", model["title"],
           "swimlane;html=1;startSize=42;rounded=1;fillColor=#F7FAFE;"
           "strokeColor=#5A708B;fontSize=19;fontStyle=1;container=1;collapsible=0;",
           230, 35, system_width, height)
    for side in ("left", "right"):
        actors = [actor for actor in model["actors"] if actor["side"] == side]
        for index, actor in enumerate(actors):
            y = actor.get("y", round(85 + (height - 85) * (index + 1) / (len(actors) + 1) - 55))
            vertex(root, actor["id"], actor["label"],
                   "shape=umlActor;verticalLabelPosition=bottom;verticalAlign=top;"
                   "html=1;fontSize=17;strokeColor=#314C6B;",
                   60 if side == "left" else right_actor_x, y, 70, 110)
    index = {"left": 0, "right": 0}
    for case in model["usecases"]:
        side = case_side(case)
        y = 85 + step * index[side]
        index[side] += 1
        vertex(root, case["id"], case["label"],
               "ellipse;whiteSpace=wrap;html=1;align=center;verticalAlign=middle;"
               f"fontSize={15 if dense else 16};fillColor=#E8F1FC;"
               "strokeColor=#3468A0;strokeWidth=1.5;",
               265 if side == "left" else right_oval_x, y, oval_width,
               54 if dense else (64 if wide else 66))
        for aid in case["actors"]:
            edge(root, f"association_{aid}_{case['id']}", aid, case["id"],
                 "edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;"
                 "endArrow=none;startArrow=none;strokeColor=#526B86;strokeWidth=1.4;")
    for index, relation in enumerate(model.get("relations", [])):
        edge(root, f"relation_{index}", relation["from"], relation["to"],
             "edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;dashed=1;"
             "endArrow=open;endFill=0;strokeColor=#6C7480;fontSize=13;",
             f'<<{relation["kind"]}>>')
    ET.indent(mxfile, space="  ")
    return mxfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--root", type=Path, default=Path.cwd())
    args = parser.parse_args()
    model = json.loads(args.model.read_text(encoding="utf-8"))
    sides = validate(model, args.root.resolve())
    args.out.mkdir(parents=True, exist_ok=True)
    puml = args.out / f'{model["slug"]}.puml'
    xml = args.out / f'{model["slug"]}.drawio'
    topic = args.out / f'{model["slug"]}.vp-topic.txt'
    puml.write_text(plantuml(model, sides), encoding="utf-8")
    ET.ElementTree(drawio(model, sides)).write(xml, encoding="utf-8", xml_declaration=True)
    topic.write_text(vp_topic(model), encoding="utf-8")
    print(puml.resolve())
    print(xml.resolve())
    print(topic.resolve())


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, json.JSONDecodeError) as error:
        print(f"error: {error}", file=sys.stderr)
        sys.exit(1)
