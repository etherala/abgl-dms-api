package com.abgl.dms.dashboard;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class DashboardRepository {

    private static final String FIND_ADMIN_CENTERS = """
            SELECT user_id,
                   branch_code,
                   branch_code AS admin_code,
                   branch_name,
                   branch_name AS admin_name,
                   branch_type,
                   display_order,
                   is_default
            FROM dms.vw_dashboard_user_branches
            WHERE LOWER(user_id) = LOWER(?)
            ORDER BY display_order, branch_code
            """;

    private static final String COUNT_PHYSICAL_STORAGE_DOCUMENTS = """
            SELECT COUNT(DISTINCT v.document_id)
            FROM dms.vw_dashboard_authorized_document v
            WHERE v.user_id = ?
              AND v.is_archived = FALSE
              AND v.physical_storage_required = TRUE
              AND v.branch_code = ?
            """;

    private static final String FIND_KPIS = """
            SELECT v.user_id, v.branch_code, v.branch_name, v.total_documents,
                   v.approved_documents, v.pending_approvals, v.expiring_30_days,
                   v.expired_documents, v.due_soon_90_days
            FROM dms.vw_ui_dashboard_kpis v
            WHERE v.user_id = ?
              AND v.branch_code = ?
            """;

    private static final String FIND_DOCUMENTS_BY_TYPE = """
            SELECT v.user_id, v.branch_code, v.branch_name,
                   v.document_type_code, v.document_type_name,
                   v.document_count, v.total_documents, v.document_percentage
            FROM dms.vw_ui_dashboard_documents_by_type v
            WHERE v.user_id = ?
              AND v.branch_code = ?
            ORDER BY document_count DESC, document_type_code
            """;

    private static final String FIND_APPROVAL_STATUS = """
            SELECT v.user_id, v.branch_code, v.branch_name,
                   v.approval_status, v.approval_status_name,
                   v.document_count, v.total_documents, v.document_percentage
            FROM dms.vw_ui_dashboard_approval_status v
            WHERE v.user_id = ?
              AND v.branch_code = ?
            ORDER BY approval_status
            """;

    private static final String FIND_EXPIRY_STATUS = """
            SELECT v.user_id, v.branch_code, v.branch_name,
                   v.expiry_status, v.expiry_status_name, v.display_order,
                   v.color_code, v.document_count, v.total_documents,
                   v.document_percentage
            FROM dms.vw_ui_dashboard_expiry_status v
            WHERE v.user_id = ?
              AND v.branch_code = ?
            ORDER BY display_order
            """;

    private static final String FIND_RECENT_DOCUMENTS = """
            SELECT v.user_id, v.branch_code, v.branch_name,
                   v.document_id, v.image_id, v.reference_code, v.entity_name,
                   v.entity_type, v.parent_code, v.collection_id, v.collection_name,
                   v.document_type_code, v.document_type_name, v.title,
                   v.document_date, v.expiry_date, v.approval_status, v."version",
                   v.doc_actual_file_name, v.doc_extension, v.doc_size,
                   v.created_by, v.created_datetime, v.updated_by, v.updated_datetime,
                   v.document_rank, v.approval_status_name
            FROM dms.vw_ui_dashboard_recent_documents v
            WHERE v.user_id = ?
              AND v.branch_code = ?
            ORDER BY v.document_rank
            LIMIT 10
            """;

    private static final String FIND_UPCOMING_EXPIRY = """
            SELECT v.user_id, v.branch_code, v.branch_name,
                   v.document_id, v.image_id, v.reference_code, v.entity_code, v.entity_name,
                   v.collection_id, v.collection_name, v.document_type_code,
                   v.document_type_name, v.document_category_code, v.document_category,
                   v.title, v.document_date, v.expiry_date, v.days_remaining,
                   v.critical_indicator, v.advance_warning_days, v.escalation_days,
                   v.approval_status, v."version", v.created_by, v.created_datetime,
                   v.approved_by, v.approved_datetime, v.expiry_status,
                   v.expiry_status_name, v.color_code, v.expiry_rank
            FROM dms.vw_ui_dashboard_upcoming_expiry v
            WHERE v.user_id = ?
              AND v.branch_code = ?
            ORDER BY v.expiry_date, v.expiry_rank
            """;

    private static final String FIND_MY_TASKS = """
            SELECT v.user_id, v.branch_code, v.branch_name,
                   v.task_type, v.task_name, v.menu_code,
                   v.display_order, v.color_code, v.task_count
            FROM dms.vw_ui_dashboard_my_tasks v
            WHERE v.user_id = ?
              AND v.branch_code = ?
            ORDER BY display_order
            """;

    private static final String FIND_RECENT_ACTIVITY = """
            WITH deduplicated AS (
                SELECT DISTINCT ON (v.activity_id)
                       v.activity_id, v.activity_category, v.workflow_type, v.action_code,
                       v.activity_description, v.document_id, v.image_id, v.reference_code,
                       v.entity_name, v.document_type_code, v.document_type_name, v.title,
                       v.performed_by, v.performed_datetime, v.color_code, v.activity_rank
                FROM dms.vw_ui_dashboard_recent_activity v
                WHERE v.user_id = ?
                  AND v.branch_code = ?
                ORDER BY v.activity_id, v.performed_datetime DESC, v.activity_rank
            )
            SELECT *
            FROM deduplicated
            ORDER BY performed_datetime DESC, activity_id DESC
            LIMIT 10
            """;

    private static final String FIND_REFRESH_INFO = """
            SELECT MAX(v.dashboard_as_of) AS dashboard_as_of,
                   MAX(v.last_activity_datetime) AS last_document_activity,
                   MAX(v.last_document_change) AS last_document_upload,
                   MAX(v.last_document_updated) AS last_document_update,
                   MAX(v.last_document_approved) AS last_document_approval,
                   MAX(v.last_document_change) AS last_document_change,
                   MAX(v.last_bank_data_refresh) AS last_bank_data_refresh
            FROM dms.vw_ui_dashboard_refresh_info v
            WHERE v.user_id = ?
              AND v.branch_code = ?
            """;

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

    private static final String FIND_VAULT_KPIS = """
            SELECT v.user_id, v.branch_code, v.branch_name, v.total_vault_records,
                   v.in_vault, v.retrieved, v.overdue_returns,
                   v.awaiting_vault_registration, v.pending_vault_approvals
            FROM dms.vw_ui_vault_dashboard_kpis v
            WHERE LOWER(v.user_id) = LOWER(?)
              AND v.branch_code = ?
            """;

    private static final String FIND_VAULT_STATUS = """
            SELECT v.user_id, v.branch_code, v.branch_name, v.status_code,
                   v.status_description, v.document_count, v.percentage, v.display_order
            FROM dms.vw_ui_vault_dashboard_status v
            WHERE LOWER(v.user_id) = LOWER(?)
              AND v.branch_code = ?
            ORDER BY v.display_order
            """;

    private static final String FIND_VAULT_PHYSICAL_TYPES = """
            SELECT v.user_id, v.branch_code, v.branch_name, v.physical_type,
                   v.pt_description, v.document_count, v.percentage, v.display_order
            FROM dms.vw_ui_vault_dashboard_physical_types v
            WHERE LOWER(v.user_id) = LOWER(?)
              AND v.branch_code = ?
            ORDER BY v.display_order
            """;

    private static final String FIND_VAULT_RETRIEVAL_TRACKING = """
            SELECT v.user_id, v.branch_code, v.branch_name, v.status_code,
                   v.status_description, v.document_count, v.display_order
            FROM dms.vw_ui_vault_dashboard_retrieval_tracking v
            WHERE LOWER(v.user_id) = LOWER(?)
              AND v.branch_code = ?
            ORDER BY v.display_order
            """;

    private static final String FIND_VAULT_RECENT_ACTIVITY = """
            SELECT v.user_id, v.branch_code, v.branch_name, v.workflow_id,
                   v.workflow_code, v.workflow_type, v.document_count,
                   v.activity_code, v.activity_description, v.activity_by,
                   v.activity_datetime, v.event_order
            FROM dms.vw_ui_vault_dashboard_recent_activity v
            WHERE LOWER(v.user_id) = LOWER(?)
              AND v.branch_code = ?
            ORDER BY v.activity_datetime DESC, v.workflow_id DESC, v.event_order DESC
            LIMIT 10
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
                    FROM dms.vw_dashboard_user_branches b
                    WHERE LOWER(b.user_id) = LOWER(?)
                      AND b.branch_code = ?
                )
                """, Boolean.class, username, adminCenterId);
        return Boolean.TRUE.equals(assigned);
    }

    public Map<String, Object> findKpis(String username, String adminCenterId) {
        Map<String, Object> kpis = queryOne(FIND_KPIS, username, branchParameters(adminCenterId));
        long physicalStorageRequired = jdbcTemplate.queryForObject(
                COUNT_PHYSICAL_STORAGE_DOCUMENTS,
                Long.class,
                username,
                adminCenterId);
        kpis.put("physical_storage_required_documents", physicalStorageRequired);
        return kpis;
    }

    public List<Map<String, Object>> findDocumentsByType(String username, String adminCenterId) {
        return queryRows(FIND_DOCUMENTS_BY_TYPE, username, branchParameters(adminCenterId));
    }

    public List<Map<String, Object>> findApprovalStatus(String username, String adminCenterId) {
        return queryRows(FIND_APPROVAL_STATUS, username, branchParameters(adminCenterId));
    }

    public List<Map<String, Object>> findExpiryStatus(String username, String adminCenterId) {
        return queryRows(FIND_EXPIRY_STATUS, username, branchParameters(adminCenterId));
    }

    public List<Map<String, Object>> findRecentDocuments(String username, String adminCenterId) {
        return queryRows(FIND_RECENT_DOCUMENTS, username, branchParameters(adminCenterId));
    }

    public List<Map<String, Object>> findUpcomingExpiry(String username, String adminCenterId) {
        return queryRows(FIND_UPCOMING_EXPIRY, username, branchParameters(adminCenterId));
    }

    public List<Map<String, Object>> findMyTasks(String username, String adminCenterId) {
        return queryRows(FIND_MY_TASKS, username, branchParameters(adminCenterId));
    }

    public List<Map<String, Object>> findRecentActivity(String username, String adminCenterId) {
        return queryRows(FIND_RECENT_ACTIVITY, username, branchParameters(adminCenterId));
    }

    public Map<String, Object> findRefreshInfo(String username, String adminCenterId) {
        return queryOne(FIND_REFRESH_INFO, username, branchParameters(adminCenterId));
    }

    public List<Map<String, Object>> findMenuPermissions(String username) {
        return jdbcTemplate.queryForList(FIND_MENU_PERMISSIONS, username);
    }

    public List<Map<String, Object>> findBankInterfaceStatus() {
        return jdbcTemplate.queryForList(FIND_BANK_INTERFACE_STATUS);
    }

    public Map<String, Object> findVaultKpis(String username, String branchCode) {
        return queryOne(FIND_VAULT_KPIS, username, branchParameters(branchCode));
    }

    public List<Map<String, Object>> findVaultStatus(String username, String branchCode) {
        return jdbcTemplate.queryForList(FIND_VAULT_STATUS, username, branchCode);
    }

    public List<Map<String, Object>> findVaultPhysicalTypes(String username, String branchCode) {
        return jdbcTemplate.queryForList(FIND_VAULT_PHYSICAL_TYPES, username, branchCode);
    }

    public List<Map<String, Object>> findVaultRetrievalTracking(String username, String branchCode) {
        return jdbcTemplate.queryForList(FIND_VAULT_RETRIEVAL_TRACKING, username, branchCode);
    }

    public List<Map<String, Object>> findVaultRecentActivity(String username, String branchCode) {
        return jdbcTemplate.queryForList(FIND_VAULT_RECENT_ACTIVITY, username, branchCode);
    }

    public DashboardGridPage findVaultGridPage(
            VaultDashboardGrid grid,
            String username,
            String branchCode,
            DashboardGridRequest request) {
        if (request.startRow() < 0 || request.endRow() <= request.startRow()
                || request.pageSize() > 200 || request.endRow() > 1_000_000
                || request.search().length() > 200) {
            throw new IllegalArgumentException("Invalid vault dashboard page request");
        }
        String sortBy = request.sortBy();
        if (sortBy != null && sortBy.regionMatches(true, 0, "v.", 0, 2)) {
            sortBy = sortBy.substring(2);
        }
        if (sortBy != null && !sortBy.isBlank() && !grid.supportsSort(sortBy)) {
            throw new IllegalArgumentException("Unsupported vault dashboard sort column");
        }
        String direction = request.sortDirection().toUpperCase(java.util.Locale.ROOT);
        if (!"ASC".equals(direction) && !"DESC".equals(direction)) {
            throw new IllegalArgumentException("Sort direction must be ASC or DESC");
        }

        StringBuilder where = new StringBuilder(" WHERE LOWER(v.user_id) = LOWER(?) AND v.branch_code = ?");
        List<Object> filterParameters = new java.util.ArrayList<>(List.of(username, branchCode));
        if (!request.search().isBlank()) {
            where.append(" AND (");
            for (int index = 0; index < grid.searchColumns().size(); index++) {
                if (index > 0) where.append(" OR ");
                where.append("LOWER(COALESCE(")
                        .append(grid.searchColumns().get(index))
                        .append("::text, '')) LIKE LOWER(?)");
                filterParameters.add("%" + request.search() + "%");
            }
            where.append(')');
        }

        String countSql = "SELECT COUNT(*) FROM " + grid.fromClause() + where;
        Long totalRows = jdbcTemplate.queryForObject(countSql, Long.class, filterParameters.toArray());
        if (totalRows == null) {
            throw new IllegalStateException("Vault dashboard count query returned no result");
        }
        String sortColumn = sortBy == null || sortBy.isBlank()
                ? "v." + grid.defaultSortColumn()
                : "v." + sortBy;
        String orderBy = sortColumn + " " + direction + " NULLS LAST";
        String tieBreakColumn = "v." + grid.tieBreakColumn();
        if (!sortColumn.equals(tieBreakColumn)) {
            orderBy += ", " + tieBreakColumn + " ASC";
        }
        List<Object> pageParameters = new java.util.ArrayList<>(filterParameters);
        pageParameters.add(request.pageSize());
        pageParameters.add(request.startRow());
        String query = "SELECT v.* FROM " + grid.fromClause() + where
                + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(query, pageParameters.toArray());
        return new DashboardGridPage(rows, totalRows, request.startRow(),
                request.startRow() + rows.size());
    }

    private List<Map<String, Object>> queryRows(
            String sql, String username, Object[] branchParameters) {
        Object[] parameters = new Object[branchParameters.length + 1];
        parameters[0] = username;
        System.arraycopy(branchParameters, 0, parameters, 1, branchParameters.length);
        return jdbcTemplate.queryForList(sql, parameters);
    }

    private Map<String, Object> queryOne(String sql, String username, Object[] branchParameters) {
        List<Map<String, Object>> rows = queryRows(sql, username, branchParameters);
        return rows.isEmpty() ? new LinkedHashMap<>() : new LinkedHashMap<>(rows.getFirst());
    }

    private static Object[] branchParameters(String branchCode) {
        return new Object[]{branchCode};
    }

}
