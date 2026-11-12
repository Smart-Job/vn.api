package smartjob.diagram;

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
    private static final String TITLE = "H\u1ec6 TH\u1ed0NG TUY\u1ec2N D\u1ee4NG TH\u00d4NG MINH SMART JOB";
    private static final int SYSTEM_HEIGHT = 1570;
    private static final String[][] ACTORS = {
        {"google", "Google Identity", "95", "380"},
        {"ai", "H\u1ec7 th\u1ed1ng AI", "95", "560"},
        {"candidate", "Ng\u01b0\u1eddi t\u00ecm vi\u1ec7c", "95", "900"},
        {"employer", "Nh\u00e0 tuy\u1ec3n d\u1ee5ng", "1560", "460"},
        {"vnpay", "VNPay", "1560", "650"},
        {"videosdk", "VideoSDK", "1560", "1240"},
        {"admin", "Qu\u1ea3n tr\u1ecb vi\u00ean", "1560", "1050"},
    };
    private static final String[][] CASES = {
        {"register_account", "\u0110\u0103ng k\u00fd t\u00e0i kho\u1ea3n", "285", "100"},
        {"login", "\u0110\u0103ng nh\u1eadp", "285", "170"},
        {"verify_email", "X\u00e1c minh email", "285", "240"},
        {"logout", "\u0110\u0103ng xu\u1ea5t", "285", "310"},
        {"change_password", "\u0110\u1ed5i m\u1eadt kh\u1ea9u", "285", "380"},
        {"google_login", "\u0110\u0103ng nh\u1eadp b\u1eb1ng Google", "285", "450"},
        {"discover_jobs", "T\u00ecm vi\u1ec7c v\u00e0 c\u00f4ng ty", "285", "520"},
        {"ai_assistant", "T\u01b0 v\u1ea5n vi\u1ec7c l\u00e0m b\u1eb1ng AI", "285", "590"},
        {"manage_cv", "Qu\u1ea3n l\u00fd CV", "285", "660"},
        {"manage_account", "Qu\u1ea3n l\u00fd th\u00f4ng tin t\u00e0i kho\u1ea3n", "285", "730"},
        {"job_recommendations", "Nh\u1eadn g\u1ee3i \u00fd vi\u1ec7c theo CV", "285", "800"},
        {"apply", "\u1ee8ng tuy\u1ec3n", "285", "870"},
        {"check_eligibility", "Ki\u1ec3m tra \u0111i\u1ec1u ki\u1ec7n \u1ee9ng tuy\u1ec3n", "285", "940"},
        {"select_cv", "Ch\u1ecdn CV \u1ee9ng tuy\u1ec3n", "285", "1010"},
        {"track_application", "Theo d\u00f5i / r\u00fat \u0111\u01a1n \u1ee9ng tuy\u1ec3n", "285", "1080"},
        {"respond_interview", "X\u00e1c nh\u1eadn / \u0111\u1ed5i l\u1ecbch ph\u1ecfng v\u1ea5n", "285", "1150"},
        {"join_online_interview", "Tham gia ph\u1ecfng v\u1ea5n tr\u1ef1c tuy\u1ebfn", "285", "1220"},
        {"respond_offer", "Ph\u1ea3n h\u1ed3i \u0111\u1ec1 ngh\u1ecb tuy\u1ec3n d\u1ee5ng", "285", "1290"},
        {"recruitment_chat", "Trao \u0111\u1ed5i tuy\u1ec3n d\u1ee5ng", "285", "1360"},
        {"notifications", "Xem th\u00f4ng b\u00e1o", "285", "1430"},
        {"request_support", "Y\u00eau c\u1ea7u h\u1ed7 tr\u1ee3", "285", "1500"},
        {"manage_company", "Qu\u1ea3n l\u00fd h\u1ed3 s\u01a1 c\u00f4ng ty", "965", "100"},
        {"company_verification", "G\u1eedi h\u1ed3 s\u01a1 x\u00e1c minh c\u00f4ng ty", "965", "170"},
        {"manage_posts", "Qu\u1ea3n l\u00fd tin tuy\u1ec3n d\u1ee5ng", "965", "240"},
        {"feature_post", "L\u00e0m n\u1ed5i b\u1eadt tin tuy\u1ec3n d\u1ee5ng", "965", "310"},
        {"buy_vip", "Mua g\u00f3i VIP / thanh to\u00e1n", "965", "380"},
        {"quote_plan", "T\u00ednh b\u00e1o gi\u00e1 g\u00f3i", "965", "450"},
        {"review_candidates", "Xem CV \u1ee9ng vi\u00ean", "965", "520"},
        {"ai_assessment", "Xem k\u1ebft qu\u1ea3 \u0111\u00e1nh gi\u00e1 AI", "965", "590"},
        {"process_applications", "X\u1eed l\u00fd \u0111\u01a1n v\u00e0 g\u1eedi \u0111\u1ec1 ngh\u1ecb", "965", "660"},
        {"manage_interviews", "L\u00ean l\u1ecbch v\u00e0 \u0111\u00e1nh gi\u00e1 ph\u1ecfng v\u1ea5n", "965", "730"},
        {"employer_dashboard", "Xem hi\u1ec7u qu\u1ea3 tuy\u1ec3n d\u1ee5ng", "965", "800"},
        {"moderate", "Duy\u1ec7t c\u00f4ng ty v\u00e0 tin \u0111\u0103ng", "965", "870"},
        {"manage_users", "Qu\u1ea3n l\u00fd ng\u01b0\u1eddi d\u00f9ng", "965", "940"},
        {"manage_catalog", "Qu\u1ea3n l\u00fd danh m\u1ee5c v\u00e0 m\u1eabu CV", "965", "1010"},
        {"manage_payments", "Qu\u1ea3n l\u00fd g\u00f3i v\u00e0 giao d\u1ecbch", "965", "1080"},
        {"admin_support", "Gi\u1ea3i quy\u1ebft y\u00eau c\u1ea7u h\u1ed7 tr\u1ee3", "965", "1150"},
        {"admin_dashboard", "Xem th\u1ed1ng k\u00ea h\u1ec7 th\u1ed1ng", "965", "1220"},
    };
    private static final String[][] ASSOCIATIONS = {
        {"candidate", "register_account"},
        {"employer", "register_account"},
        {"candidate", "login"},
        {"employer", "login"},
        {"admin", "login"},
        {"candidate", "verify_email"},
        {"employer", "verify_email"},
        {"candidate", "logout"},
        {"employer", "logout"},
        {"admin", "logout"},
        {"candidate", "change_password"},
        {"employer", "change_password"},
        {"admin", "change_password"},
        {"candidate", "google_login"},
        {"google", "google_login"},
        {"candidate", "discover_jobs"},
        {"candidate", "ai_assistant"},
        {"ai", "ai_assistant"},
        {"candidate", "manage_cv"},
        {"candidate", "manage_account"},
        {"employer", "manage_account"},
        {"admin", "manage_account"},
        {"candidate", "job_recommendations"},
        {"ai", "job_recommendations"},
        {"candidate", "apply"},
        {"candidate", "track_application"},
        {"candidate", "respond_interview"},
        {"candidate", "join_online_interview"},
        {"employer", "join_online_interview"},
        {"videosdk", "join_online_interview"},
        {"candidate", "respond_offer"},
        {"candidate", "recruitment_chat"},
        {"employer", "recruitment_chat"},
        {"candidate", "notifications"},
        {"employer", "notifications"},
        {"candidate", "request_support"},
        {"employer", "request_support"},
        {"employer", "manage_company"},
        {"employer", "company_verification"},
        {"employer", "manage_posts"},
        {"employer", "feature_post"},
        {"employer", "buy_vip"},
        {"vnpay", "buy_vip"},
        {"employer", "review_candidates"},
        {"employer", "ai_assessment"},
        {"ai", "ai_assessment"},
        {"employer", "process_applications"},
        {"employer", "manage_interviews"},
        {"employer", "employer_dashboard"},
        {"admin", "moderate"},
        {"admin", "manage_users"},
        {"admin", "manage_catalog"},
        {"admin", "manage_payments"},
        {"admin", "admin_support"},
        {"admin", "admin_dashboard"},
    };
    private static final String[][] RELATIONS = {
        {"extend", "google_login", "login"},
        {"include", "apply", "check_eligibility"},
        {"include", "apply", "select_cv"},
        {"extend", "company_verification", "manage_company"},
        {"extend", "feature_post", "manage_posts"},
        {"include", "buy_vip", "quote_plan"},
        {"extend", "ai_assessment", "review_candidates"},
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
            view.setBounds(Integer.parseInt(spec[2]), Integer.parseInt(spec[3]), 48, 78);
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
                relation.setFrom(caseModels.get(link[1]));
                relation.setTo(caseModels.get(link[2]));
                IExtendUIModel connector = (IExtendUIModel) manager.createConnector(
                    diagram, relation, caseViews.get(link[1]), caseViews.get(link[2]), null);
                connector.setConnectorStyle(IConnectorUIModel.CS_RECTI_LINEAR);
            }
        }
        manager.openDiagram(diagram);
    }
}
