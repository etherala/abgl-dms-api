package com.abgl.dms.repository;

import com.abgl.dms.audit.AppAuditItem;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AppAuditRepositoryTest {

    @Test
    void scopesSharedAuditQueryByWorkflowTypeAndAllWorkflowCodes() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        AppAuditRepository repository = new AppAuditRepository(jdbcTemplate);

        repository.findByWorkflowCodes("USER_MAINTENANCE", java.util.List.of("admin7", "WB:admin7"));

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(
                sqlCaptor.capture(),
                org.mockito.ArgumentMatchers.<RowMapper<AppAuditItem>>any(),
                eq("USER_MAINTENANCE"), eq("admin7"), eq("WB:admin7"));
        assertTrue(sqlCaptor.getValue().contains("wflow_type = ? AND wflow_code IN (?, ?)"));
        assertTrue(sqlCaptor.getValue().contains("ORDER BY action_at DESC, audit_id DESC"));
    }

    @Test
    void sharedAuditItemsUseCamelCaseRecordProperties() {
        AppAuditItem item = new AppAuditItem(
                246, "I", "DOC_UPLOAD", "390", "admin", null, "Saved document draft", "Draft.");

        assertTrue(item.toString().contains("auditId=246"));
        assertTrue(item.toString().contains("workflowType=DOC_UPLOAD"));
    }

    @Test
    void vaultRecordQueryIncludesItsApprovedWorkbenchHistory() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        AppAuditRepository repository = new AppAuditRepository(jdbcTemplate);

        repository.findVaultRecordAudit("VAULT_STORAGE", "51");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(
                sqlCaptor.capture(),
                org.mockito.ArgumentMatchers.<RowMapper<AppAuditItem>>any(),
                eq("VAULT_STORAGE"), eq("51"), eq("VAULT_STORAGE"), eq("51"));
        assertTrue(sqlCaptor.getValue().contains("action_description = 'Approved vault record'"));
        assertTrue(sqlCaptor.getValue().contains("substring(remarks FROM '(WB:[[:alnum:]-]+)')"));
    }

    @Test
    void vaultWorkbenchQueryIncludesItsApprovalEvent() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        AppAuditRepository repository = new AppAuditRepository(jdbcTemplate);

        repository.findVaultWorkbenchAudit(
                "VAULT_STORAGE", "WB:request-1", "Approved workbench request: WB:request-1");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(
                sqlCaptor.capture(),
                org.mockito.ArgumentMatchers.<RowMapper<AppAuditItem>>any(),
                eq("VAULT_STORAGE"), eq("WB:request-1"),
                eq("Approved workbench request: WB:request-1"));
        assertTrue(sqlCaptor.getValue().contains("action_description = 'Approved vault record'"));
    }
}
