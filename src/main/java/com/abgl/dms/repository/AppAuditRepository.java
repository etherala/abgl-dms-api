package com.abgl.dms.repository;

import com.abgl.dms.audit.AppAuditItem;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Repository
public class AppAuditRepository {

    private static final String COLUMNS = """
            audit_id, action_type, wflow_type, wflow_code, action_by,
            action_at, action_description, remarks
            """;

    private final JdbcTemplate jdbcTemplate;

    public AppAuditRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<AppAuditItem> findByWorkflowCodes(String workflowType, List<String> workflowCodes) {
        String placeholders = String.join(", ", Collections.nCopies(workflowCodes.size(), "?"));
        List<Object> parameters = new ArrayList<>();
        parameters.add(workflowType);
        parameters.addAll(workflowCodes);
        return jdbcTemplate.query("""
                SELECT %s
                FROM dms.app_audit
                WHERE wflow_type = ? AND wflow_code IN (%s)
                ORDER BY action_at DESC, audit_id DESC
                """.formatted(COLUMNS, placeholders), this::mapItem, parameters.toArray());
    }

    public List<AppAuditItem> findVaultRecordAudit(String workflowType, String workflowCode) {
        return jdbcTemplate.query("""
                SELECT %s
                FROM dms.app_audit
                WHERE wflow_type = ?
                  AND (
                      wflow_code = ?
                      OR wflow_code IN (
                          SELECT substring(remarks FROM '(WB:[[:alnum:]-]+)')
                          FROM dms.app_audit
                          WHERE wflow_type = ? AND wflow_code = ?
                            AND action_type = 'A'
                            AND action_description = 'Approved vault record'
                      )
                  )
                ORDER BY action_at DESC, audit_id DESC
                """.formatted(COLUMNS), this::mapItem,
                workflowType, workflowCode, workflowType, workflowCode);
    }

    public List<AppAuditItem> findVaultWorkbenchAudit(
            String workflowType, String workflowCode, String approvalRemarks) {
        return jdbcTemplate.query("""
                SELECT %s
                FROM dms.app_audit
                WHERE wflow_type = ?
                  AND (
                      wflow_code = ?
                      OR (
                          action_type = 'A'
                          AND action_description = 'Approved vault record'
                          AND remarks = ?
                      )
                  )
                ORDER BY action_at DESC, audit_id DESC
                """.formatted(COLUMNS), this::mapItem, workflowType, workflowCode, approvalRemarks);
    }

    private AppAuditItem mapItem(ResultSet rs, int rowNum) throws SQLException {
        return new AppAuditItem(
                rs.getLong("audit_id"),
                rs.getString("action_type"),
                rs.getString("wflow_type"),
                rs.getString("wflow_code"),
                rs.getString("action_by"),
                rs.getObject("action_at", OffsetDateTime.class),
                rs.getString("action_description"),
                rs.getString("remarks"));
    }
}
