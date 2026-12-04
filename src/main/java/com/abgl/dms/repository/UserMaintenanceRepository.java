package com.abgl.dms.repository;

import com.abgl.dms.usermaintenance.UserAdminCenterInput;
import com.abgl.dms.usermaintenance.UserMaintenanceInput;
import com.abgl.dms.usermaintenance.UserMaintenancePage;
import com.abgl.dms.usermaintenance.UserMaintenanceRecord;
import com.abgl.dms.usermaintenance.UserMaintenanceSearch;
import com.abgl.dms.usermaintenance.UserMaintenanceSummary;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Repository
public class UserMaintenanceRepository {

    private static final String WORKFLOW_TYPE = "USER_MAINTENANCE";

    private static final String WORKBENCH_COLUMNS = """
            uid, user_id, employee_id, first_name, middle_name, last_name, email,
            department, mobile, phone, country, status, is_active, created_by,
            created_datetime, updated_by, updated_datetime, approved_by,
            approved_datetime, version, submitted_by, submitted_datetime,
            rejected_by, rejected_datetime, rejection_remarks, action_type,
            NULL::timestamptz AS archived_datetime
            """;

    private static final String MASTER_COLUMNS = """
            uid, user_id, employee_id, first_name, middle_name, last_name, email,
            department, mobile, phone, country, status, is_active, created_by,
            created_datetime, updated_by, updated_datetime, approved_by,
            approved_datetime, version, NULL::varchar AS submitted_by,
            NULL::timestamptz AS submitted_datetime, NULL::varchar AS rejected_by,
            NULL::timestamptz AS rejected_datetime, NULL::varchar AS rejection_remarks,
            NULL::varchar AS action_type, NULL::timestamptz AS archived_datetime
            """;

    private static final String HISTORY_COLUMNS = """
            uid, user_id, employee_id, first_name, middle_name, last_name, email,
            department, mobile, phone, country, status, is_active, created_by,
            created_datetime, updated_by, updated_datetime, approved_by,
            approved_datetime, version, NULL::varchar AS submitted_by,
            NULL::timestamptz AS submitted_datetime, NULL::varchar AS rejected_by,
            NULL::timestamptz AS rejected_datetime, NULL::varchar AS rejection_remarks,
            action_type, archived_datetime
            """;

    private static final RowMapper<UserMaintenanceRecord> WORKBENCH_RECORD_MAPPER =
            (rs, rowNum) -> mapRecord(rs, true);
    private static final RowMapper<UserMaintenanceRecord> MASTER_RECORD_MAPPER =
            (rs, rowNum) -> mapRecord(rs, false);

    private final JdbcTemplate jdbcTemplate;

    public UserMaintenanceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public UserMaintenanceRecord createDraft(UserMaintenanceInput input, String username, String ipAddress) {
        lockNaturalKey(input.userId());
        assertUserIdAvailable(input.userId(), null);
        assertUniqueEmailAndEmployee(input, null);

        Long uid = jdbcTemplate.queryForObject("""
                INSERT INTO dms.user_wb
                    (user_id, employee_id, first_name, middle_name, last_name, email,
                     department, mobile, phone, country, status, is_active, created_by,
                     version, action_type)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'I', ?, ?, 1, 'INSERT')
                RETURNING uid
                """, Long.class, input.userId(), input.employeeId(), input.firstName(),
                input.middleName(), input.lastName(), input.email(), input.department(),
                input.mobile(), input.phone(), input.country(), active(input), username);
        replaceWorkbenchMappings(input, username, uid);
        insertAudit("I", workbenchAuditCode(input.userId()), username,
                "Created user draft", "User record created as a draft.", ipAddress);
        return findRecord(input.userId());
    }

    @Transactional
    public UserMaintenanceRecord createEditDraft(
            String userId, UserMaintenanceInput input, String username, String ipAddress) {
        lockNaturalKey(userId);
        assertUserIdAvailable(userId, userId);
        if (!exists("SELECT EXISTS (SELECT 1 FROM dms.user_master WHERE user_id = ?)", userId)) {
            throw new IllegalArgumentException("Approved user not found");
        }
        assertUniqueEmailAndEmployee(input, userId);

        Integer version = Objects.requireNonNull(jdbcTemplate.queryForObject(
                "SELECT version + 1 FROM dms.user_master WHERE user_id = ? FOR UPDATE",
                Integer.class, userId));
        Long uid = jdbcTemplate.queryForObject("""
                INSERT INTO dms.user_wb
                    (user_id, employee_id, first_name, middle_name, last_name, email,
                     department, mobile, phone, country, status, is_active, created_by,
                     version, action_type)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'I', ?, ?, ?, 'UPDATE')
                RETURNING uid
                """, Long.class, userId, input.employeeId(), input.firstName(),
                input.middleName(), input.lastName(), input.email(), input.department(),
                input.mobile(), input.phone(), input.country(), active(input), username, version);
        replaceWorkbenchMappings(input, username, uid);
        insertAudit("U", workbenchAuditCode(userId), username,
                "Created user edit draft", "Approved user edit created as a draft.", ipAddress);
        return findRecord(userId);
    }

    @Transactional
    public UserMaintenanceRecord updateDraft(
            String userId, UserMaintenanceInput input, String username, String ipAddress) {
        lockNaturalKey(userId);
        assertUniqueEmailAndEmployee(input, userId);
        int updated = jdbcTemplate.update("""
                UPDATE dms.user_wb
                   SET employee_id = ?, first_name = ?, middle_name = ?, last_name = ?,
                       email = ?, department = ?, mobile = ?, phone = ?, country = ?,
                       is_active = ?, status = 'I', updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                       submitted_by = NULL, submitted_datetime = NULL, rejected_by = NULL,
                       rejected_datetime = NULL, rejection_remarks = NULL
                 WHERE user_id = ? AND status IN ('I', 'R')
                """, input.employeeId(), input.firstName(), input.middleName(), input.lastName(),
                input.email(), input.department(), input.mobile(), input.phone(), input.country(),
                active(input), username, userId);
        if (updated != 1) {
            throw new IllegalStateException("Draft not found or cannot be edited in its current status");
        }
        Long uid = workbenchUid(userId);
        replaceWorkbenchMappings(input, username, uid);
        insertAudit("U", workbenchAuditCode(userId), username,
                "Updated user draft", "User workbench record updated.", ipAddress);
        return findRecord(userId);
    }

    @Transactional
    public UserMaintenanceRecord submit(String userId, String username, String ipAddress) {
        int updated = jdbcTemplate.update("""
                UPDATE dms.user_wb
                   SET status = 'P', submitted_by = ?, submitted_datetime = CURRENT_TIMESTAMP,
                       updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                 WHERE user_id = ? AND status = 'I'
                """, username, username, userId);
        if (updated != 1) {
            throw new IllegalStateException("Only a draft user can be submitted");
        }
        insertAudit("P", workbenchAuditCode(userId), username,
                "Submitted user request", "User record submitted for approval.", ipAddress);
        return findRecord(userId);
    }

    @Transactional
    public UserMaintenanceRecord reject(
            String userId, String username, String reason, String ipAddress) {
        int updated = jdbcTemplate.update("""
                UPDATE dms.user_wb
                   SET status = 'R', rejected_by = ?, rejected_datetime = CURRENT_TIMESTAMP,
                       rejection_remarks = ?, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                 WHERE user_id = ? AND status = 'P'
                """, username, reason, username, userId);
        if (updated != 1) {
            throw new IllegalStateException("Only a pending user can be rejected");
        }
        insertAudit("R", workbenchAuditCode(userId), username,
                "Rejected user request", reason, ipAddress);
        return findRecord(userId);
    }

    @Transactional
    public UserMaintenanceRecord approve(String userId, String username, String ipAddress) {
        UserMaintenanceRecord draft = findWorkbenchForUpdate(userId);
        if (!"P".equals(draft.status())) {
            throw new IllegalStateException("Only a pending user can be approved");
        }
        archiveAndPromote(draft, username);
        deleteWorkbenchMappings(userId);
        jdbcTemplate.update("DELETE FROM dms.user_wb WHERE user_id = ?", userId);
        jdbcTemplate.update("""
                UPDATE dms.app_audit
                   SET wflow_code = ?
                 WHERE wflow_type = ? AND wflow_code = ?
                """, userId, WORKFLOW_TYPE, workbenchAuditCode(userId));
        insertAudit("A", userId, username,
                "Approved user record", "User workbench request approved.", ipAddress);
        return findRecord(userId);
    }

    @Transactional
    public UserMaintenanceRecord deleteDraft(String userId, String username, String ipAddress) {
        UserMaintenanceRecord draft = findWorkbenchForUpdate(userId);
        if (!"I".equals(draft.status()) && !"R".equals(draft.status())) {
            throw new IllegalStateException("Only an initial or rejected draft can be deleted");
        }
        insertAudit("D", workbenchAuditCode(userId), username,
                "Deleted user draft", "User workbench record deleted.", ipAddress);
        deleteWorkbenchMappings(userId);
        jdbcTemplate.update("DELETE FROM dms.user_wb WHERE user_id = ?", userId);
        return draft;
    }

    public UserMaintenanceRecord findRecord(String userId) {
        UserMaintenanceRecord record;
        try {
            record = jdbcTemplate.queryForObject(
                    "SELECT " + WORKBENCH_COLUMNS + " FROM dms.user_wb WHERE user_id = ?",
                    WORKBENCH_RECORD_MAPPER, userId);
        } catch (EmptyResultDataAccessException noWorkbenchRecord) {
            try {
                record = jdbcTemplate.queryForObject(
                        "SELECT " + MASTER_COLUMNS + " FROM dms.user_master WHERE user_id = ?",
                        MASTER_RECORD_MAPPER, userId);
            } catch (EmptyResultDataAccessException noMasterRecord) {
                throw new IllegalArgumentException("User not found");
            }
        }
        return withMappings(record, record.workbench() ? "wb" : "mst", false);
    }

    public UserMaintenanceRecord findApprovedRecord(String userId) {
        try {
            UserMaintenanceRecord record = jdbcTemplate.queryForObject(
                    "SELECT " + MASTER_COLUMNS + " FROM dms.user_master WHERE user_id = ?",
                    MASTER_RECORD_MAPPER, userId);
            return withMappings(record, "mst", false);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Approved user not found");
        }
    }

    public List<UserMaintenanceRecord> findHistory(String userId) {
        List<UserMaintenanceRecord> history = jdbcTemplate.query(
                "SELECT " + HISTORY_COLUMNS + " FROM dms.user_au WHERE user_id = ? ORDER BY version DESC",
                MASTER_RECORD_MAPPER, userId);
        return history.stream().map(record -> withMappings(record, "au", true)).toList();
    }

    public UserMaintenancePage search(UserMaintenanceSearch search, int page, int size) {
        if ("D".equals(search.status())) {
            return new UserMaintenancePage(List.of(), page, size, 0);
        }
        String source = "A".equals(search.status())
                ? """
                    SELECT user_id, employee_id, first_name, last_name, email, status, is_active,
                           department, country, version, NULL::varchar AS action_type, updated_datetime
                      FROM dms.user_master
                    """
                : """
                    SELECT user_id, employee_id, first_name, last_name, email, status, is_active,
                           department, country, version, action_type, updated_datetime
                      FROM dms.user_wb
                    UNION ALL
                    SELECT m.user_id, m.employee_id, m.first_name, m.last_name, m.email, m.status,
                           m.is_active, m.department, m.country, m.version,
                           NULL::varchar AS action_type, m.updated_datetime
                      FROM dms.user_master m
                     WHERE NOT EXISTS (SELECT 1 FROM dms.user_wb w WHERE w.user_id = m.user_id)
                    """;
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        List<Object> parameters = new ArrayList<>();
        addLike(where, parameters, "user_id", search.userId());
        addLike(where, parameters, "employee_id", search.employeeId());
        addLike(where, parameters, "first_name", search.firstName());
        addLike(where, parameters, "last_name", search.lastName());
        addLike(where, parameters, "email", search.email());
        if (search.status() != null) {
            where.append(" AND status = ?");
            parameters.add(search.status());
        }
        if (search.isActive() != null) {
            where.append(" AND is_active = ?");
            parameters.add(search.isActive());
        }
        String cte = "WITH users AS (" + source + ") SELECT ";
        Long total = jdbcTemplate.queryForObject(
                cte + "COUNT(*) FROM users" + where, Long.class, parameters.toArray());
        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(size);
        pageParameters.add((long) page * size);
        List<UserMaintenanceSummary> items = jdbcTemplate.query(
                cte + """
                        user_id, employee_id, first_name, last_name, email, status, is_active,
                        department, country, version, action_type, updated_datetime
                        FROM users
                        """ + where + " ORDER BY user_id LIMIT ? OFFSET ?",
                (rs, rowNum) -> new UserMaintenanceSummary(
                        rs.getString("user_id"), rs.getString("employee_id"),
                        rs.getString("first_name"), rs.getString("last_name"),
                        rs.getString("email"), rs.getString("department"), rs.getString("country"),
                        rs.getString("status"), rs.getBoolean("is_active"),
                        rs.getInt("version"), rs.getString("action_type"),
                        rs.getObject("updated_datetime", OffsetDateTime.class)),
                pageParameters.toArray());
        return new UserMaintenancePage(items, page, size, Objects.requireNonNull(total));
    }

    public List<UserMaintenanceSummary> findPending() {
        return jdbcTemplate.query("""
                SELECT user_id, employee_id, first_name, last_name, email, status, is_active,
                       department, country, version, action_type, updated_datetime
                  FROM dms.user_wb
                 WHERE status = 'P'
                 ORDER BY submitted_datetime, user_id
                """, (rs, rowNum) -> new UserMaintenanceSummary(
                rs.getString("user_id"), rs.getString("employee_id"),
                rs.getString("first_name"), rs.getString("last_name"),
                rs.getString("email"), rs.getString("department"), rs.getString("country"),
                rs.getString("status"), rs.getBoolean("is_active"),
                rs.getInt("version"), rs.getString("action_type"),
                rs.getObject("updated_datetime", OffsetDateTime.class)));
    }

    public boolean isUserIdAvailable(String userId) {
        return !exists("""
                SELECT EXISTS (SELECT 1 FROM dms.user_master WHERE LOWER(user_id) = LOWER(?))
                    OR EXISTS (SELECT 1 FROM dms.user_wb WHERE LOWER(user_id) = LOWER(?))
                """, userId, userId);
    }

    private void archiveAndPromote(UserMaintenanceRecord draft, String username) {
        UserMaintenanceRecord current = findMaster(draft.userId());
        if (current != null) {
            archiveMaster(draft.userId());
            archiveMappings(draft.userId());
            updateMaster(draft, username);
            deleteMasterMappings(draft.userId());
        } else {
            if (!"INSERT".equals(draft.actionType())) {
                throw new IllegalStateException("Approved user does not exist for this edit");
            }
            Long uid = nextMasterUid();
            jdbcTemplate.update("""
                    INSERT INTO dms.user_master
                        (uid, user_id, employee_id, first_name, middle_name, last_name, email,
                         department, mobile, phone, country, status, is_active, created_by,
                         created_datetime, approved_by, approved_datetime, version)
                    SELECT ?, user_id, employee_id, first_name, middle_name, last_name, email,
                           department, mobile, phone, country, 'A', is_active, created_by,
                           created_datetime, ?, CURRENT_TIMESTAMP, version
                      FROM dms.user_wb WHERE user_id = ?
                    """, uid, username, draft.userId());
        }
        promoteMappings(draft.userId(), username, draft.version());
    }

    private void updateMaster(UserMaintenanceRecord draft, String username) {
        jdbcTemplate.update("""
                UPDATE dms.user_master m
                   SET employee_id = w.employee_id, first_name = w.first_name,
                       middle_name = w.middle_name, last_name = w.last_name, email = w.email,
                       department = w.department, mobile = w.mobile, phone = w.phone,
                       country = w.country, status = 'A', is_active = w.is_active,
                       updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                       approved_by = ?, approved_datetime = CURRENT_TIMESTAMP, version = w.version
                  FROM dms.user_wb w
                 WHERE m.user_id = w.user_id AND m.user_id = ?
                """, username, username, draft.userId());
    }

    private void archiveMaster(String userId) {
        jdbcTemplate.update("""
                INSERT INTO dms.user_au
                    (uid, user_id, employee_id, first_name, middle_name, last_name, email,
                     department, mobile, phone, country, status, is_active, created_by,
                     created_datetime, updated_by, updated_datetime, approved_by,
                     approved_datetime, version, action_type)
                SELECT uid, user_id, employee_id, first_name, middle_name, last_name, email,
                       department, mobile, phone, country, status, is_active, created_by,
                       created_datetime, updated_by, updated_datetime, approved_by,
                       approved_datetime, version, 'UPDATE'
                  FROM dms.user_master WHERE user_id = ?
                """, userId);
    }

    void archiveMappings(String userId) {
        jdbcTemplate.update("""
                INSERT INTO dms.app_user_role_au
                    (user_role_id, user_id, role_id, version, is_active, created_by, created_datetime,
                     updated_by, updated_datetime, approved_by, approved_datetime)
                SELECT user_role_id, user_id, role_id, version, is_active, created_by, created_datetime,
                       updated_by, updated_datetime, approved_by, approved_datetime
                  FROM dms.app_user_role_mst WHERE user_id = ?
                """, userId);
        jdbcTemplate.update("""
                INSERT INTO dms.app_user_doc_collection_au
                    (user_collection_id, user_id, collection_id, version, is_active, created_by, created_datetime,
                     updated_by, updated_datetime, approved_by, approved_datetime)
                SELECT user_collection_id, user_id, collection_id, version, is_active, created_by, created_datetime,
                       updated_by, updated_datetime, approved_by, approved_datetime
                  FROM dms.app_user_doc_collection_mst WHERE user_id = ?
                """, userId);
        jdbcTemplate.update("""
                INSERT INTO dms.app_user_rpt_group_au
                    (user_rpt_group_id, user_id, report_group_id, version, is_active, created_by, created_datetime,
                     updated_by, updated_datetime, approved_by, approved_datetime)
                SELECT user_rpt_group_id, user_id, report_group_id, version, is_active, created_by, created_datetime,
                       updated_by, updated_datetime, approved_by, approved_datetime
                  FROM dms.app_user_rpt_group_mst WHERE user_id = ?
                """, userId);
        jdbcTemplate.update("""
                INSERT INTO dms.app_user_admin_center_au
                    (user_admin_center_id, user_id, admin_center_id, admin_center_type, version, is_active, created_by,
                     created_datetime, updated_by, updated_datetime, approved_by, approved_datetime)
                SELECT user_admin_center_id, user_id, admin_center_id, admin_center_type, version, is_active, created_by,
                       created_datetime, updated_by, updated_datetime, approved_by, approved_datetime
                  FROM dms.app_user_admin_center_mst WHERE user_id = ?
                """, userId);
    }

    private void deleteMasterMappings(String userId) {
        jdbcTemplate.update("DELETE FROM dms.app_user_role_mst WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM dms.app_user_doc_collection_mst WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM dms.app_user_rpt_group_mst WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM dms.app_user_admin_center_mst WHERE user_id = ?", userId);
    }

    void promoteMappings(String userId, String username, int version) {
        jdbcTemplate.update("""
                INSERT INTO dms.app_user_role_mst
                    (user_role_id, user_id, role_id, version, is_active, created_by, created_datetime,
                     updated_by, updated_datetime, approved_by, approved_datetime)
                SELECT user_role_id, user_id, role_id, ?, is_active, created_by, created_datetime,
                       updated_by, updated_datetime, ?, CURRENT_TIMESTAMP
                  FROM dms.app_user_role_wb WHERE user_id = ?
                """, version, username, userId);
        jdbcTemplate.update("""
                INSERT INTO dms.app_user_doc_collection_mst
                    (user_collection_id, user_id, collection_id, version, is_active, created_by, created_datetime,
                     updated_by, updated_datetime, approved_by, approved_datetime)
                SELECT user_collection_id, user_id, collection_id, ?, is_active, created_by, created_datetime,
                       updated_by, updated_datetime, ?, CURRENT_TIMESTAMP
                  FROM dms.app_user_doc_collection_wb WHERE user_id = ?
                """, version, username, userId);
        jdbcTemplate.update("""
                INSERT INTO dms.app_user_rpt_group_mst
                    (user_rpt_group_id, user_id, report_group_id, version, is_active, created_by, created_datetime,
                     updated_by, updated_datetime, approved_by, approved_datetime)
                SELECT user_rpt_group_id, user_id, report_group_id, ?, is_active, created_by, created_datetime,
                       updated_by, updated_datetime, ?, CURRENT_TIMESTAMP
                  FROM dms.app_user_rpt_group_wb WHERE user_id = ?
                """, version, username, userId);
        jdbcTemplate.update("""
                INSERT INTO dms.app_user_admin_center_mst
                    (user_admin_center_id, user_id, admin_center_id, admin_center_type, version, is_active, created_by,
                     created_datetime, updated_by, updated_datetime, approved_by, approved_datetime)
                SELECT user_admin_center_id, user_id, admin_center_id, admin_center_type, ?, is_active, created_by,
                       created_datetime, updated_by, updated_datetime, ?, CURRENT_TIMESTAMP
                  FROM dms.app_user_admin_center_wb WHERE user_id = ?
                """, version, username, userId);
    }

    private void replaceWorkbenchMappings(UserMaintenanceInput input, String username, Long uid) {
        deleteWorkbenchMappings(input.userId());
        int version = versionForWorkbench(uid);
        for (Long roleId : safe(input.roleIds())) {
            jdbcTemplate.update("""
                    INSERT INTO dms.app_user_role_wb (user_id, role_id, version, is_active, created_by)
                    VALUES (?, ?, ?, TRUE, ?)
                    """, input.userId(), roleId, version, username);
        }
        for (String collectionId : safe(input.collectionIds())) {
            jdbcTemplate.update("""
                    INSERT INTO dms.app_user_doc_collection_wb
                        (user_id, collection_id, version, is_active, created_by)
                    VALUES (?, ?, ?, TRUE, ?)
                    """, input.userId(), collectionId, version, username);
        }
        for (String reportGroupId : safe(input.reportGroupIds())) {
            jdbcTemplate.update("""
                    INSERT INTO dms.app_user_rpt_group_wb
                        (user_id, report_group_id, version, is_active, created_by)
                    VALUES (?, ?, ?, TRUE, ?)
                    """, input.userId(), reportGroupId, version, username);
        }
        for (UserAdminCenterInput adminCenter : safe(input.adminCenters())) {
            jdbcTemplate.update("""
                    INSERT INTO dms.app_user_admin_center_wb
                        (user_id, admin_center_id, admin_center_type, version, is_active, created_by)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, input.userId(), adminCenter.adminCenterId(), adminCenter.adminCenterType(),
                    version, adminCenter.isActive() == null || adminCenter.isActive(), username);
        }
    }

    private void deleteWorkbenchMappings(String userId) {
        jdbcTemplate.update("DELETE FROM dms.app_user_role_wb WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM dms.app_user_doc_collection_wb WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM dms.app_user_rpt_group_wb WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM dms.app_user_admin_center_wb WHERE user_id = ?", userId);
    }

    private void insertAudit(
            String action, String workflowCode, String username,
            String description, String remarks, String ipAddress) {
        jdbcTemplate.update("""
                INSERT INTO dms.app_audit (
                    action_type, wflow_type, wflow_code, action_by,
                    action_description, remarks, ip_address
                ) VALUES (?, ?, ?, ?, ?, ?, ?::inet)
                """, action, WORKFLOW_TYPE, workflowCode, username, description, remarks, ipAddress);
    }

    private static String workbenchAuditCode(String userId) {
        return "WB:" + userId;
    }

    private UserMaintenanceRecord withMappings(
            UserMaintenanceRecord record, String suffix, boolean versioned) {
        String versionFilter = versioned ? " AND version = ?" : "";
        Object[] mappingParameters = versioned
                ? new Object[]{record.userId(), record.version()}
                : new Object[]{record.userId()};
        List<Long> roles = jdbcTemplate.query(
                "SELECT role_id FROM dms.app_user_role_" + suffix
                        + " WHERE user_id = ? AND is_active = TRUE" + versionFilter + " ORDER BY role_id",
                (rs, rowNum) -> rs.getLong("role_id"), mappingParameters);
        List<String> collections = jdbcTemplate.query(
                "SELECT collection_id FROM dms.app_user_doc_collection_" + suffix
                        + " WHERE user_id = ? AND is_active = TRUE" + versionFilter + " ORDER BY collection_id",
                (rs, rowNum) -> rs.getString("collection_id"), mappingParameters);
        List<String> reportGroups = jdbcTemplate.query(
                "SELECT report_group_id FROM dms.app_user_rpt_group_" + suffix
                        + " WHERE user_id = ? AND is_active = TRUE" + versionFilter + " ORDER BY report_group_id",
                (rs, rowNum) -> rs.getString("report_group_id"), mappingParameters);
        List<UserAdminCenterInput> adminCenters = jdbcTemplate.query(
                "SELECT admin_center_id, admin_center_type, is_active FROM dms.app_user_admin_center_"
                        + suffix + " WHERE user_id = ?" + versionFilter
                        + " ORDER BY admin_center_type, admin_center_id",
                (rs, rowNum) -> new UserAdminCenterInput(
                        rs.getString("admin_center_id"), rs.getString("admin_center_type"),
                        rs.getBoolean("is_active")), mappingParameters);
        return copy(record, roles, collections, reportGroups, adminCenters);
    }

    private UserMaintenanceRecord findWorkbenchForUpdate(String userId) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT " + WORKBENCH_COLUMNS + " FROM dms.user_wb WHERE user_id = ? FOR UPDATE",
                    WORKBENCH_RECORD_MAPPER, userId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Workbench user not found");
        }
    }

    private UserMaintenanceRecord findMaster(String userId) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT " + MASTER_COLUMNS + " FROM dms.user_master WHERE user_id = ? FOR UPDATE",
                    MASTER_RECORD_MAPPER, userId);
        } catch (EmptyResultDataAccessException exception) {
            return null;
        }
    }

    private Long workbenchUid(String userId) {
        Long uid = jdbcTemplate.queryForObject(
                "SELECT uid FROM dms.user_wb WHERE user_id = ?", Long.class, userId);
        return Objects.requireNonNull(uid);
    }

    private int versionForWorkbench(Long uid) {
        Integer version = jdbcTemplate.queryForObject(
                "SELECT version FROM dms.user_wb WHERE uid = ?", Integer.class, uid);
        return Objects.requireNonNull(version);
    }

    private Long nextMasterUid() {
        acquireAdvisoryLock("user-maintenance:master-uid");
        Long uid = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(uid), 0) + 1 FROM dms.user_master", Long.class);
        return Objects.requireNonNull(uid);
    }

    private void lockNaturalKey(String userId) {
        acquireAdvisoryLock("user-maintenance:user:" + userId.toLowerCase(Locale.ROOT));
    }

    private void acquireAdvisoryLock(String key) {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement =
                         connection.prepareStatement("SELECT pg_advisory_xact_lock(hashtext(?))")) {
                statement.setString(1, key);
                statement.execute();
            }
            return null;
        });
    }

    private void assertUserIdAvailable(String userId, String allowedMasterUserId) {
        if (exists("SELECT EXISTS (SELECT 1 FROM dms.user_wb WHERE LOWER(user_id) = LOWER(?))", userId)) {
            throw new IllegalStateException("A workbench record already exists for user_id");
        }
        if (allowedMasterUserId == null
                && exists("SELECT EXISTS (SELECT 1 FROM dms.user_master WHERE LOWER(user_id) = LOWER(?))",
                userId)) {
            throw new IllegalStateException("user_id is already in use");
        }
        if (allowedMasterUserId != null && !allowedMasterUserId.equals(userId)) {
            throw new IllegalStateException("user_id cannot be changed");
        }
    }

    private void assertUniqueEmailAndEmployee(UserMaintenanceInput input, String allowedUserId) {
        List<String> uniquenessKeys = new ArrayList<>();
        uniquenessKeys.add("user-maintenance:email:" + input.email().toLowerCase(Locale.ROOT));
        if (input.employeeId() != null && !input.employeeId().isBlank()) {
            uniquenessKeys.add("user-maintenance:employee:" + input.employeeId().toLowerCase(Locale.ROOT));
        }
        uniquenessKeys.stream().sorted().forEach(this::acquireAdvisoryLock);
        if (exists("""
                SELECT EXISTS (SELECT 1 FROM dms.user_master
                                WHERE LOWER(email) = LOWER(?) AND user_id <> COALESCE(?, ''))
                    OR EXISTS (SELECT 1 FROM dms.user_wb
                                WHERE LOWER(email) = LOWER(?) AND user_id <> COALESCE(?, ''))
                """, input.email(), allowedUserId, input.email(), allowedUserId)) {
            throw new IllegalStateException("email is already in use");
        }
        if (input.employeeId() != null && !input.employeeId().isBlank()
                && exists("""
                SELECT EXISTS (SELECT 1 FROM dms.user_master
                                WHERE LOWER(employee_id) = LOWER(?) AND user_id <> COALESCE(?, ''))
                    OR EXISTS (SELECT 1 FROM dms.user_wb
                                WHERE LOWER(employee_id) = LOWER(?) AND user_id <> COALESCE(?, ''))
                """, input.employeeId(), allowedUserId, input.employeeId(), allowedUserId)) {
            throw new IllegalStateException("employee_id is already in use");
        }
    }

    private boolean exists(String sql, Object... args) {
        Boolean exists = jdbcTemplate.queryForObject(sql, Boolean.class, args);
        return Boolean.TRUE.equals(exists);
    }

    private static void addLike(StringBuilder where, List<Object> parameters, String column, String value) {
        if (value != null && !value.isBlank()) {
            where.append(" AND LOWER(").append(column).append(") LIKE LOWER(?)");
            parameters.add("%" + value.trim() + "%");
        }
    }

    private static boolean active(UserMaintenanceInput input) {
        return input.isActive() == null || input.isActive();
    }

    private static <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }

    private static UserMaintenanceRecord copy(
            UserMaintenanceRecord record,
            List<Long> roles,
            List<String> collections,
            List<String> reportGroups,
            List<UserAdminCenterInput> adminCenters) {
        return new UserMaintenanceRecord(
                record.uid(), record.userId(), record.employeeId(), record.firstName(),
                record.middleName(), record.lastName(), record.email(), record.department(),
                record.mobile(), record.phone(), record.country(), record.status(), record.isActive(),
                record.createdBy(), record.createdDatetime(), record.updatedBy(), record.updatedDatetime(),
                record.archivedDatetime(),
                record.approvedBy(), record.approvedDatetime(), record.version(), record.submittedBy(),
                record.submittedDatetime(), record.rejectedBy(), record.rejectedDatetime(),
                record.rejectionRemarks(), record.actionType(), record.workbench(), roles,
                collections, reportGroups, adminCenters);
    }

    private static UserMaintenanceRecord mapRecord(ResultSet rs, boolean workbench) throws SQLException {
        return new UserMaintenanceRecord(
                rs.getLong("uid"), rs.getString("user_id"), rs.getString("employee_id"),
                rs.getString("first_name"), rs.getString("middle_name"), rs.getString("last_name"),
                rs.getString("email"), rs.getString("department"), rs.getString("mobile"),
                rs.getString("phone"), rs.getString("country"), rs.getString("status"),
                rs.getBoolean("is_active"), rs.getString("created_by"),
                rs.getObject("created_datetime", OffsetDateTime.class), rs.getString("updated_by"),
                rs.getObject("updated_datetime", OffsetDateTime.class),
                rs.getObject("archived_datetime", OffsetDateTime.class),
                rs.getString("approved_by"),
                rs.getObject("approved_datetime", OffsetDateTime.class), rs.getInt("version"),
                rs.getString("submitted_by"), rs.getObject("submitted_datetime", OffsetDateTime.class),
                rs.getString("rejected_by"), rs.getObject("rejected_datetime", OffsetDateTime.class),
                rs.getString("rejection_remarks"), rs.getString("action_type"),
                workbench,
                List.of(), List.of(), List.of(), List.of());
    }
}
