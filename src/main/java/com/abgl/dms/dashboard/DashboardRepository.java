package com.abgl.dms.dashboard;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class DashboardRepository {

    private static final String CENTER_ASSIGNMENT_FILTER = """
            EXISTS (
                SELECT 1
                FROM dms.app_user_admin_center_mst ac
                JOIN dms.app_metadata_droplist amd
                  ON amd.md_code = ac.admin_center_id
                 AND amd.md_type = 'ADMIN_CENTERS'
                 AND amd.is_active = TRUE
                 AND amd.status = 'A'
                WHERE LOWER(ac.user_id) = LOWER(?)
                  AND ac.is_active = TRUE
                  AND ac.admin_center_id = v.admin_center_id
                  AND (? = 'ALL' OR ac.admin_center_id = ?)
            )
            """;

    private static final String AND_CENTER_ASSIGNMENT_FILTER = " AND " + CENTER_ASSIGNMENT_FILTER.trim();

    private static final String KPI_FILTER = """
            WHERE v.user_id = ?
            """ + AND_CENTER_ASSIGNMENT_FILTER;

    private static final String FIND_ADMIN_CENTERS = """
            SELECT DISTINCT amd.md_code AS admin_code, amd.md_desc AS admin_name
            FROM dms.app_user_admin_center_mst ac
            JOIN dms.app_metadata_droplist amd
              ON ac.admin_center_id = amd.md_code
            WHERE LOWER(ac.user_id) = LOWER(?)
              AND ac.is_active = TRUE
              AND amd.md_type = 'ADMIN_CENTERS'
              AND amd.is_active = TRUE
              AND amd.status = 'A'
            ORDER BY amd.md_desc
            """;

    private static final String COUNT_PHYSICAL_STORAGE_DOCUMENTS = """
            SELECT COUNT(DISTINCT v.document_id)
            FROM dms.vw_dashboard_authorized_document_v2 v
            WHERE v.user_id = ?
              AND v.is_archived = FALSE
              AND v.physical_storage_required = TRUE
            """ + AND_CENTER_ASSIGNMENT_FILTER;

    private static final String FIND_KPIS = """
            SELECT COALESCE(SUM(v.total_documents), 0) AS total_documents,
                   COALESCE(SUM(v.approved_documents), 0) AS approved_documents,
                   COALESCE(SUM(v.pending_approvals), 0) AS pending_approvals,
                   COALESCE(SUM(v.expiring_30_days), 0) AS expiring_30_days,
                   COALESCE(SUM(v.expired_documents), 0) AS expired_documents
            FROM dms.vw_ui_dashboard_kpis_v2 v
            """ + KPI_FILTER;

    private static final String FIND_DOCUMENTS_BY_TYPE = """
            WITH grouped AS (
                SELECT v.document_type_code,
                       v.document_type_name,
                       SUM(v.document_count)::bigint AS document_count
                FROM dms.vw_ui_dashboard_documents_by_type_v2 v
                WHERE v.user_id = ?
                """ + AND_CENTER_ASSIGNMENT_FILTER + """
                GROUP BY v.document_type_code, v.document_type_name
            )
            SELECT document_type_code,
                   document_type_name,
                   document_count,
                   SUM(document_count) OVER () AS total_documents,
                   CASE WHEN SUM(document_count) OVER () = 0 THEN 0
                        ELSE ROUND(document_count * 100.0 / SUM(document_count) OVER (), 1)
                   END AS document_percentage
            FROM grouped
            ORDER BY document_count DESC, document_type_code
            """;

    private static final String FIND_APPROVAL_STATUS = """
            WITH grouped AS (
                SELECT v.approval_status,
                       v.approval_status_name,
                       SUM(v.document_count)::bigint AS document_count
                FROM dms.vw_ui_dashboard_approval_status_v2 v
                WHERE v.user_id = ?
                """ + AND_CENTER_ASSIGNMENT_FILTER + """
                GROUP BY v.approval_status, v.approval_status_name
            )
            SELECT approval_status,
                   approval_status_name,
                   document_count,
                   SUM(document_count) OVER () AS total_documents,
                   CASE WHEN SUM(document_count) OVER () = 0 THEN 0
                        ELSE ROUND(document_count * 100.0 / SUM(document_count) OVER (), 1)
                   END AS document_percentage
            FROM grouped
            ORDER BY approval_status
            """;

    private static final String FIND_EXPIRY_STATUS = """
            WITH grouped AS (
                SELECT v.expiry_status,
                       v.expiry_status_name,
                       MIN(v.display_order) AS display_order,
                       MIN(v.color_code) AS color_code,
                       SUM(v.document_count)::bigint AS document_count
                FROM dms.vw_ui_dashboard_expiry_status_v2 v
                WHERE v.user_id = ?
                """ + AND_CENTER_ASSIGNMENT_FILTER + """
                GROUP BY v.expiry_status, v.expiry_status_name
            )
            SELECT expiry_status,
                   expiry_status_name,
                   display_order,
                   color_code,
                   document_count,
                   SUM(document_count) OVER () AS total_documents,
                   CASE WHEN SUM(document_count) OVER () = 0 THEN 0
                        ELSE ROUND(document_count * 100.0 / SUM(document_count) OVER (), 1)
                   END AS document_percentage
            FROM grouped
            ORDER BY display_order
            """;

    private static final String FIND_RECENT_DOCUMENTS = """
            WITH deduplicated AS (
                SELECT DISTINCT ON (v.document_id)
                       v.document_id, v.image_id, v.reference_code, v.entity_name,
                       v.collection_name, v.document_type_code, v.document_type_name,
                       v.title, v.approval_status, v.approval_status_name, v."version",
                       v.document_date, v.expiry_date, v.collection_id,
                       v.doc_actual_file_name, v.doc_extension, v.doc_size,
                       v.created_by, v.created_datetime, v.updated_by, v.updated_datetime,
                       v.document_rank
                FROM dms.vw_ui_dashboard_recent_documents_v2 v
                WHERE v.user_id = ?
                """ + AND_CENTER_ASSIGNMENT_FILTER + """
                ORDER BY v.document_id, v.created_datetime DESC, v.document_rank
            )
            SELECT *
            FROM deduplicated
            ORDER BY created_datetime DESC, document_id DESC
            LIMIT 10
            """;

    private static final String FIND_UPCOMING_EXPIRY = """
            SELECT v.document_id, v.image_id, v.reference_code, v.entity_code, v.entity_name,
                   v.collection_id, v.collection_name, v.document_type_code,
                   v.document_type_name, v.document_category_code, v.document_category,
                   v.title, v.document_date, v.expiry_date, v.days_remaining,
                   v.critical_indicator, v.advance_warning_days, v.escalation_days,
                   v.approval_status, v."version", v.created_by, v.created_datetime,
                   v.approved_by, v.approved_datetime, v.expiry_status,
                   v.expiry_status_name, v.color_code, v.expiry_rank
            FROM dms.vw_ui_dashboard_upcoming_expiry_30d_v2 v
            WHERE v.user_id = ?
            """ + AND_CENTER_ASSIGNMENT_FILTER + """
            ORDER BY v.expiry_date, v.expiry_rank
            """;

    private static final String FIND_MY_TASKS = """
            SELECT v.task_type,
                   v.task_name,
                   v.menu_code,
                   MIN(v.display_order) AS display_order,
                   MIN(v.color_code) AS color_code,
                   SUM(v.task_count)::bigint AS task_count
            FROM dms.vw_ui_dashboard_my_tasks_v2 v
            WHERE v.user_id = ?
            """ + AND_CENTER_ASSIGNMENT_FILTER + """
            GROUP BY v.task_type, v.task_name, v.menu_code
            ORDER BY display_order
            """;

    private static final String FIND_RECENT_ACTIVITY = """
            WITH deduplicated AS (
                SELECT DISTINCT ON (v.activity_id)
                       v.activity_id, v.activity_category, v.workflow_type, v.action_code,
                       v.activity_description, v.document_id, v.image_id, v.reference_code,
                       v.entity_name, v.document_type_code, v.document_type_name, v.title,
                       v.performed_by, v.performed_datetime, v.color_code, v.activity_rank
                FROM dms.vw_ui_dashboard_recent_activity_v2 v
                WHERE v.user_id = ?
                """ + AND_CENTER_ASSIGNMENT_FILTER + """
                ORDER BY v.activity_id, v.performed_datetime DESC, v.activity_rank
            )
            SELECT *
            FROM deduplicated
            ORDER BY performed_datetime DESC, activity_id DESC
            LIMIT 10
            """;

    private static final String FIND_REFRESH_INFO = """
            SELECT MAX(v.dashboard_as_of) AS dashboard_as_of,
                   MAX(v.last_document_activity) AS last_document_activity,
                   MAX(v.last_document_upload) AS last_document_upload,
                   MAX(v.last_document_update) AS last_document_update,
                   MAX(v.last_document_approval) AS last_document_approval,
                   MAX(v.last_document_change) AS last_document_change,
                   MAX(v.last_bank_data_refresh) AS last_bank_data_refresh
            FROM dms.vw_ui_dashboard_refresh_info_v2 v
            """ + KPI_FILTER;

    private static final String FIND_MENU_PERMISSIONS = """
            SELECT DISTINCT v.user_id, v.menu_code, v.menu_name
            FROM dms.vw_user_menu_permissions_v2 v
            WHERE LOWER(v.user_id) = LOWER(?)
            ORDER BY v.menu_code
            """;

    private static final String FIND_BANK_INTERFACE_STATUS = """
            SELECT interface_name, active_side, load_side, batch_id,
                   load_status, validation_status, switch_status,
                   load_start_datetime, load_end_datetime,
                   source_record_count, loaded_record_count, rejected_record_count,
                   last_successful_switch_datetime, time_since_last_refresh,
                   current_load_duration, error_message, updated_datetime
            FROM dms.vw_bank_interface_status_v2
            """;

    private final JdbcTemplate jdbcTemplate;

    public DashboardRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Map<String, Object>> findAdminCenters(String username) {
        return jdbcTemplate.queryForList(FIND_ADMIN_CENTERS, username);
    }

    public boolean isAdminCenterAssigned(String username, String adminCenterId) {
        Boolean assigned = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM dms.app_user_admin_center_mst ac
                    JOIN dms.app_metadata_droplist amd
                      ON amd.md_code = ac.admin_center_id
                     AND amd.md_type = 'ADMIN_CENTERS'
                     AND amd.is_active = TRUE
                     AND amd.status = 'A'
                    WHERE LOWER(ac.user_id) = LOWER(?)
                      AND ac.admin_center_id = ?
                      AND ac.is_active = TRUE
                )
                """, Boolean.class, username, adminCenterId);
        return Boolean.TRUE.equals(assigned);
    }

    public Map<String, Object> findKpis(String username, String adminCenterId) {
        Map<String, Object> kpis = queryOne(FIND_KPIS, username, centerParameters(username, adminCenterId));
        long physicalStorageRequired = jdbcTemplate.queryForObject(
                COUNT_PHYSICAL_STORAGE_DOCUMENTS,
                Long.class,
                username,
                username,
                adminCenterId,
                adminCenterId);
        kpis.put("physical_storage_required_documents", physicalStorageRequired);
        return kpis;
    }

    public List<Map<String, Object>> findDocumentsByType(String username, String adminCenterId) {
        return queryRows(FIND_DOCUMENTS_BY_TYPE, username, centerParameters(username, adminCenterId));
    }

    public List<Map<String, Object>> findApprovalStatus(String username, String adminCenterId) {
        return queryRows(FIND_APPROVAL_STATUS, username, centerParameters(username, adminCenterId));
    }

    public List<Map<String, Object>> findExpiryStatus(String username, String adminCenterId) {
        return queryRows(FIND_EXPIRY_STATUS, username, centerParameters(username, adminCenterId));
    }

    public List<Map<String, Object>> findRecentDocuments(String username, String adminCenterId) {
        return queryRows(FIND_RECENT_DOCUMENTS, username, centerParameters(username, adminCenterId));
    }

    public List<Map<String, Object>> findUpcomingExpiry(String username, String adminCenterId) {
        return queryRows(FIND_UPCOMING_EXPIRY, username, centerParameters(username, adminCenterId));
    }

    public List<Map<String, Object>> findMyTasks(String username, String adminCenterId) {
        return queryRows(FIND_MY_TASKS, username, centerParameters(username, adminCenterId));
    }

    public List<Map<String, Object>> findRecentActivity(String username, String adminCenterId) {
        return queryRows(FIND_RECENT_ACTIVITY, username, centerParameters(username, adminCenterId));
    }

    public Map<String, Object> findRefreshInfo(String username, String adminCenterId) {
        return queryOne(FIND_REFRESH_INFO, username, centerParameters(username, adminCenterId));
    }

    public List<Map<String, Object>> findMenuPermissions(String username) {
        return jdbcTemplate.queryForList(FIND_MENU_PERMISSIONS, username);
    }

    public List<Map<String, Object>> findBankInterfaceStatus() {
        return jdbcTemplate.queryForList(FIND_BANK_INTERFACE_STATUS);
    }

    private List<Map<String, Object>> queryRows(
            String sql, String username, Object[] centerParameters) {
        Object[] parameters = new Object[centerParameters.length + 1];
        parameters[0] = username;
        System.arraycopy(centerParameters, 0, parameters, 1, centerParameters.length);
        return jdbcTemplate.queryForList(sql, parameters);
    }

    private Map<String, Object> queryOne(String sql, String username, Object[] centerParameters) {
        List<Map<String, Object>> rows = queryRows(sql, username, centerParameters);
        return rows.isEmpty() ? new LinkedHashMap<>() : new LinkedHashMap<>(rows.getFirst());
    }

    private static Object[] centerParameters(String username, String adminCenterId) {
        return new Object[]{username, adminCenterId, adminCenterId};
    }

}
