#!/usr/bin/env python3
"""Build a Visual Paradigm Desktop plug-in from a source-backed use-case model."""

import argparse
import json
import subprocess
import sys
import zipfile
from pathlib import Path
from string import Template

from generate import validate


JAVA = Template(r'''package smartjob.diagram;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import com.vp.plugin.ApplicationManager;
import com.vp.plugin.DiagramManager;
import com.vp.plugin.VPPlugin;
import com.vp.plugin.VPPluginInfo;
import com.vp.plugin.action.VPAction;
import com.vp.plugin.action.VPActionController;
import com.vp.plugin.diagram.IConnectorUIModel;
import com.vp.plugin.diagram.IUseCaseDiagramUIModel;
import com.vp.plugin.diagram.connector.IAssociationUIModel;
import com.vp.plugin.diagram.connector.IExtendUIModel;
import com.vp.plugin.diagram.connector.IIncludeUIModel;
import com.vp.plugin.diagram.shape.IActorUIModel;
import com.vp.plugin.diagram.shape.ISystemUIModel;
import com.vp.plugin.diagram.shape.IUseCaseUIModel;
import com.vp.plugin.model.IActor;
import com.vp.plugin.model.IAssociation;
import com.vp.plugin.model.IExtend;
import com.vp.plugin.model.IInclude;
import com.vp.plugin.model.ISystem;
import com.vp.plugin.model.IUseCase;
import com.vp.plugin.model.factory.IModelElementFactory;

public final class SmartJobUseCasePlugin implements VPPlugin, VPActionController {
    private static final String TITLE = $TITLE;
    private static final int SYSTEM_HEIGHT = $SYSTEM_HEIGHT;
    private static final String[][] ACTORS = {
$ACTORS
    };
    private static final String[][] CASES = {
$CASES
    };
    private static final String[][] ASSOCIATIONS = {
$ASSOCIATIONS
    };
    private static final String[][] RELATIONS = {
$RELATIONS
    };

    @Override public void loaded(VPPluginInfo info) { }
    @Override public void unloaded() { }
    @Override public void update(VPAction action) { action.setEnabled(true); }

    @Override public void performAction(VPAction action) {
        DiagramManager manager = ApplicationManager.instance().getDiagramManager();
        IModelElementFactory factory = IModelElementFactory.instance();
        IUseCaseDiagramUIModel diagram = (IUseCaseDiagramUIModel)
            manager.createDiagram(DiagramManager.DIAGRAM_TYPE_USE_CASE_DIAGRAM);
        diagram.setName(TITLE);
        diagram.setConnectorStyle(IConnectorUIModel.CS_RECTI_LINEAR);
        diagram.setShowUseCaseExtensionPoint(false);

        ISystem system = factory.createSystem();
        system.setName(TITLE);
        ISystemUIModel systemUI = (ISystemUIModel) manager.createDiagramElement(diagram, system);
        systemUI.setBounds(250, 40, 1250, SYSTEM_HEIGHT);
        systemUI.setBackground(new Color(115, 205, 238));

        Map<String, IActor> actorModels = new HashMap<>();
        Map<String, IActorUIModel> actorViews = new HashMap<>();
        for (String[] spec : ACTORS) {
            IActor actor = factory.createActor();
            actor.setName(spec[1]);
            IActorUIModel view = (IActorUIModel) manager.createDiagramElement(diagram, actor);
            int x = Integer.parseInt(spec[2]);
            int y = Integer.parseInt(spec[3]);
            view.setBounds(x, y, 48, 78);
            view.getCaptionUIModel().setBounds(x - 54, y + 78, 156, 24);
            actorModels.put(spec[0], actor);
            actorViews.put(spec[0], view);
        }

        Map<String, IUseCase> caseModels = new HashMap<>();
        Map<String, IUseCaseUIModel> caseViews = new HashMap<>();
        for (String[] spec : CASES) {
            IUseCase useCase = factory.createUseCase();
            useCase.setName(spec[1]);
            system.addChild(useCase);
            IUseCaseUIModel view = (IUseCaseUIModel) manager.createDiagramElement(diagram, useCase);
            systemUI.addChild(view);
            view.setBounds(Integer.parseInt(spec[2]), Integer.parseInt(spec[3]), 500, 52);
            view.setShowExtensionPoint(false);
            view.setBackground(new Color(231, 246, 253));
            caseModels.put(spec[0], useCase);
            caseViews.put(spec[0], view);
        }

        for (String[] link : ASSOCIATIONS) {
            IAssociation relation = factory.createAssociation();
            relation.setFrom(actorModels.get(link[0]));
            relation.setTo(caseModels.get(link[1]));
            IAssociationUIModel connector = (IAssociationUIModel) manager.createConnector(
                diagram, relation, actorViews.get(link[0]), caseViews.get(link[1]), null);
            connector.setConnectorStyle(IConnectorUIModel.CS_RECTI_LINEAR);
            connector.setConnectorLineJumps(IConnectorUIModel.CLJ_GAP);
        }
        for (String[] link : RELATIONS) {
            if ("include".equals(link[0])) {
                IInclude relation = factory.createInclude();
                relation.setFrom(caseModels.get(link[1]));
                relation.setTo(caseModels.get(link[2]));
                IIncludeUIModel connector = (IIncludeUIModel) manager.createConnector(
                    diagram, relation, caseViews.get(link[1]), caseViews.get(link[2]), null);
                connector.setConnectorStyle(IConnectorUIModel.CS_RECTI_LINEAR);
            } else {
                IExtend relation = factory.createExtend();
                relation.setFrom(caseModels.get(link[2]));
                relation.setTo(caseModels.get(link[1]));
                IExtendUIModel connector = (IExtendUIModel) manager.createConnector(
                    diagram, relation, caseViews.get(link[2]), caseViews.get(link[1]), null);
                connector.setConnectorStyle(IConnectorUIModel.CS_RECTI_LINEAR);
            }
        }
        manager.openDiagram(diagram);
    }
}
''')


def j(value):
    return json.dumps(str(value), ensure_ascii=True)


def rows(items):
    return "\n".join("        {" + ", ".join(j(part) for part in item) + "}," for item in items)


def layout(model, sides):
    cases = {case["id"]: case for case in model["usecases"]}

    def side(case):
        if case["actors"]:
            return sides[case["actors"][0]]
        for relation in model.get("relations", []):
            other = (relation["from"] if relation["to"] == case["id"] else
                     relation["to"] if relation["from"] == case["id"] else None)
            if other and cases[other]["actors"]:
                return sides[cases[other]["actors"][0]]
        raise ValueError("Cannot place " + case["id"])

    count = {"left": 0, "right": 0}
    positioned = []
    for case in model["usecases"]:
        lane = side(case)
        x = 285 if lane == "left" else 965
        y = 100 + 70 * count[lane]
        count[lane] += 1
        positioned.append((case["id"], case["label"], x, y))
    height = max(650, 100 + 70 * max(count.values()))
    actors = [(a["id"], a["label"], 95 if a["side"] == "left" else 1560,
               a.get("y", height // 2)) for a in model["actors"]]
    return actors, positioned, height


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--vp-home", type=Path, required=True)
    parser.add_argument("--javac", type=Path, required=True)
    args = parser.parse_args()
    model = json.loads(args.model.read_text(encoding="utf-8"))
    sides = validate(model, Path.cwd().resolve())
    openapi = args.vp_home / "lib" / "openapi.jar"
    if not openapi.is_file() or not args.javac.is_file():
        raise ValueError("Visual Paradigm Open API or javac not found")
    actors, cases, height = layout(model, sides)
    associations = [(actor, case["id"]) for case in model["usecases"] for actor in case["actors"]]
    relations = [(r["kind"], r["from"], r["to"]) for r in model.get("relations", [])]
    package = args.out / "smart-job-usecase-plugin"
    source = package / "src" / "smartjob" / "diagram" / "SmartJobUseCasePlugin.java"
    source.parent.mkdir(parents=True, exist_ok=True)
    source.write_text(JAVA.substitute(
        TITLE=j(model["title"]), SYSTEM_HEIGHT=str(height), ACTORS=rows(actors),
        CASES=rows(cases), ASSOCIATIONS=rows(associations), RELATIONS=rows(relations)),
        encoding="utf-8")
    classes = package / "classes"
    classes.mkdir(parents=True, exist_ok=True)
    subprocess.run([str(args.javac), "--release", "11", "-encoding", "UTF-8", "-cp", str(openapi),
                    "-d", str(classes), str(source)], check=True)
    class_file = classes / "smartjob" / "diagram" / "SmartJobUseCasePlugin.class"
    jar_path = package / "lib" / "smart-job-usecase.jar"
    jar_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(jar_path, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.write(class_file, "smartjob/diagram/SmartJobUseCasePlugin.class")
    plugin_xml = '''<?xml version="1.0" encoding="UTF-8"?>
<plugin id="smartjob.usecase" name="Smart Job Use Case" description="Create Smart Job use case diagram" provider="Smart Job" class="smartjob.diagram.SmartJobUseCasePlugin">
  <runtime><library path="lib/smart-job-usecase.jar" relativePath="true"/></runtime>
  <actionSets><actionSet id="smartjob.usecase.actions">
    <toolbar id="smartjob.usecase.toolbar" orientation="north" index="last"/>
    <action id="smartjob.usecase.generate" actionType="generalAction" label="Tao Use Case Smart Job" tooltip="Create native Smart Job use case diagram" style="normal" toolbarPath="smartjob.usecase.toolbar/#">
      <actionController class="smartjob.diagram.SmartJobUseCasePlugin"/>
    </action>
  </actionSet></actionSets>
</plugin>
'''
    (package / "plugin.xml").write_text(plugin_xml, encoding="utf-8")
    zip_path = args.out / "smart-job-usecase-plugin.zip"
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.write(package / "plugin.xml", "plugin.xml")
        archive.write(jar_path, "lib/smart-job-usecase.jar")
    print(zip_path.resolve())
    print(f"{len(actors)} actors; {len(cases)} use cases; {len(relations)} native relations")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, subprocess.CalledProcessError, json.JSONDecodeError) as error:
        print(f"error: {error}", file=sys.stderr)
        sys.exit(1)
