package org.backend.post.service;

/** Read existing optional columns through row JSON; never adds columns or changes Employer writes. */
public final class PostAdditionalSql {
    private PostAdditionalSql() {}
    public static final String FIELDS = """
jsonb_build_object(
        'startTime', to_char((to_jsonb(p)->>'start_time')::timestamptz AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
        'endTime', to_char((to_jsonb(p)->>'end_time')::timestamptz AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
        'workingHourPerDay', to_jsonb(p)->'working_hour_per_day',
        'workingDayCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'working_day_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'working_day_codes')::jsonb END,
        'workingShiftCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'working_shift_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'working_shift_codes')::jsonb END,
        'languageCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'language_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'language_codes')::jsonb END,
        'industryCode', to_jsonb(p)->'industry_code',
        'requiredDocumentCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'required_document_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'required_document_codes')::jsonb END,
        'workConditionCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'work_condition_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'work_condition_codes')::jsonb END,
        'workEquipmentCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'work_equipment_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'work_equipment_codes')::jsonb END,
        'featureJob', to_jsonb(p)->'is_feature_job',
        'featureDuration', to_jsonb(p)->'feature_duration',
        'featureStartTime', to_char((to_jsonb(p)->>'feature_start_time')::timestamptz AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
        'urgentHiring', to_jsonb(p)->'urgent_hiring',
        'autoApproveApplication', to_jsonb(p)->'auto_approve_application',
        'payrollCycle', to_jsonb(p)->'payroll_cycle'
    )
""";
    public static final String REVIEW = """
jsonb_build_object(
        'startTime', to_char((to_jsonb(p)->>'start_time')::timestamptz AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
        'endTime', to_char((to_jsonb(p)->>'end_time')::timestamptz AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
        'workingHourPerDay', to_jsonb(p)->'working_hour_per_day',
        'workingDayCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'working_day_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'working_day_codes')::jsonb END,
        'workingShiftCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'working_shift_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'working_shift_codes')::jsonb END,
        'languageCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'language_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'language_codes')::jsonb END,
        'industryCode', to_jsonb(p)->'industry_code',
        'requiredDocumentCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'required_document_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'required_document_codes')::jsonb END,
        'workConditionCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'work_condition_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'work_condition_codes')::jsonb END,
        'workEquipmentCodes', CASE WHEN NULLIF(BTRIM(to_jsonb(p)->>'work_equipment_codes'), '') IS NULL THEN NULL ELSE (to_jsonb(p)->>'work_equipment_codes')::jsonb END,
        'payrollCycle', to_jsonb(p)->'payroll_cycle'
    )
""";
    public static final String CONTENT = """
        jsonb_build_object('post',
          (to_jsonb(p)-ARRAY['created_at','created_by','last_modified_at','last_modified_by',
            'version','content_revision','submitted_revision','approved_revision','review_submitted_at',
            'moderation_reason','moderation_status','status','active_date','receive_notify_new_application',
            'is_feature_job','feature_duration','feature_start_time','urgent_hiring','auto_approve_application',
            'skill_codes','benefit_codes','working_day_codes','working_shift_codes','language_codes',
            'required_document_codes','work_condition_codes','work_equipment_codes',
            'salary_min_amount','salary_max_amount','salary_amount','salary_currency',
            'salary_period','salary_mode','salary_target','salary_is_deleted']) || jsonb_build_object(
            'skill_codes',NULLIF(BTRIM(to_jsonb(p)->>'skill_codes'),'')::jsonb,
            'benefit_codes',NULLIF(BTRIM(to_jsonb(p)->>'benefit_codes'),'')::jsonb,
            'working_day_codes',NULLIF(BTRIM(to_jsonb(p)->>'working_day_codes'),'')::jsonb,
            'working_shift_codes',NULLIF(BTRIM(to_jsonb(p)->>'working_shift_codes'),'')::jsonb,
            'language_codes',NULLIF(BTRIM(to_jsonb(p)->>'language_codes'),'')::jsonb,
            'required_document_codes',NULLIF(BTRIM(to_jsonb(p)->>'required_document_codes'),'')::jsonb,
            'work_condition_codes',NULLIF(BTRIM(to_jsonb(p)->>'work_condition_codes'),'')::jsonb,
            'work_equipment_codes',NULLIF(BTRIM(to_jsonb(p)->>'work_equipment_codes'),'')::jsonb),
          'salary',s.salary_json,
          'location',to_jsonb(a)-ARRAY['created_at','created_by','last_modified_at','last_modified_by'])
        """;
    private static final String RAW = "SELECT p.id,p.status AS post_status,p.created_at AS queue_time,"
            + "COALESCE(p.status='ACTIVE' AND (p.active_date IS NULL OR p.active_date<=CURRENT_TIMESTAMP) "
            + "AND (p.expire_date IS NULL OR p.expire_date>CURRENT_TIMESTAMP) "
            + "AND c.verification_status='VERIFIED' AND NOT c.is_deleted,FALSE) AS review_eligible,"
            + FIELDS + " AS fields," + REVIEW + " AS reviewed," + CONTENT + " AS review_content,"
            + "(hashtextextended(jsonb_build_object('post',to_jsonb(p),'salary',s.salary_json,'location',to_jsonb(a),'decision',e.id)::text,0) & 4503599627370495) AS version,"
            + "e.id AS last_event_id,e.new_status AS last_status,e.reason,e.occurred_at AS last_reviewed_at,e.snapshot->'reviewContent' AS reviewed_content "
            + "FROM employer_posts p LEFT JOIN companies c ON c.id=p.company_id "
            + "LEFT JOIN LATERAL (SELECT CASE WHEN p.salary_mode IS NULL THEN NULL ELSE jsonb_build_object("
            + "'id',p.salary_id,'min_amount',p.salary_min_amount,'max_amount',p.salary_max_amount,"
            + "'amount',p.salary_amount,'currency',p.salary_currency,'period',p.salary_period,"
            + "'salary_mode',p.salary_mode,'salary_target',p.salary_target,'is_deleted',p.salary_is_deleted) END AS salary_json) s ON TRUE "
            + "LEFT JOIN addresses a ON a.id=p.location_id "
            + "LEFT JOIN LATERAL(SELECT id,new_status,reason,occurred_at,snapshot FROM post_moderation_reviews WHERE post_id=p.id ORDER BY id DESC LIMIT 1)e ON TRUE WHERE NOT p.is_deleted";
    public static final String PROJECTION = "SELECT d.*,(hashtextextended(d.review_content::text,0) & 4503599627370495) AS content_revision,"
            + "COALESCE(d.review_content=d.reviewed_content,FALSE) AS content_current,"
            + "COALESCE(d.last_status IN ('HIDDEN','REJECTED'),FALSE) AS publication_held,"
            + "CASE WHEN d.last_status IN ('HIDDEN','REJECTED') THEN d.last_status "
            + "WHEN d.review_content=d.reviewed_content AND d.last_status='APPROVED' THEN 'APPROVED' "
            + "WHEN d.review_eligible THEN 'PENDING' ELSE 'NOT_SUBMITTED' END AS moderation_status FROM (" + RAW + ")d";
}
