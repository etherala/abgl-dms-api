package com.abgl.dms.dashboard;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DashboardRepositoryTest {

    @Test
    void menuPermissionsUsesThePlanViewAndCaseInsensitiveUsername() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findMenuPermissions("Alice");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(sqlCaptor.capture(), eq("Alice"));
        assertTrue(sqlCaptor.getValue().contains("dms.vw_user_menu_permissions_v2"));
        assertTrue(sqlCaptor.getValue().contains("LOWER(v.user_id) = LOWER(?)"));
    }

    @Test
    void bankInterfaceStatusUsesThePlanView() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findBankInterfaceStatus();

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(sqlCaptor.capture());
        assertTrue(sqlCaptor.getValue().contains("dms.vw_bank_interface_status_v2"));
    }

    @Test
    void recentDocumentsLimitIsTen() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findRecentDocuments("alice", "ALL");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(
                sqlCaptor.capture(),
                any(Object[].class));
        assertTrue(sqlCaptor.getValue().contains("LIMIT 10"));
    }

    @Test
    void recentDocumentsProjectionIncludesPlanFields() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findRecentDocuments("alice", "ALL");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(sqlCaptor.capture(), any(Object[].class));
        assertTrue(sqlCaptor.getValue().contains("v.document_date"));
        assertTrue(sqlCaptor.getValue().contains("v.doc_extension"));
        assertTrue(sqlCaptor.getValue().contains("v.document_rank"));
    }

    @Test
    void upcomingExpiryProjectionIncludesPlanFields() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findUpcomingExpiry("alice", "ALL");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(sqlCaptor.capture(), any(Object[].class));
        assertTrue(sqlCaptor.getValue().contains("v.expiry_status"));
        assertTrue(sqlCaptor.getValue().contains("v.critical_indicator"));
        assertTrue(sqlCaptor.getValue().contains("v.expiry_rank"));
    }

    @Test
    void refreshInfoFiltersBySelectedBranchCode() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findRefreshInfo("alice", "HQ");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(sqlCaptor.capture(), any(Object[].class));
        assertTrue(sqlCaptor.getValue().contains("AND v.branch_code = ?"));
        assertFalse(sqlCaptor.getValue().contains("admin_center_id"));
        assertTrue(sqlCaptor.getValue().contains("MAX(v.last_activity_datetime) AS last_document_activity"));
        assertTrue(sqlCaptor.getValue().contains("MAX(v.last_document_updated) AS last_document_update"));
        assertTrue(sqlCaptor.getValue().contains("MAX(v.last_document_approved) AS last_document_approval"));
        assertTrue(sqlCaptor.getValue().contains("MAX(v.last_document_change) AS last_document_upload"));
    }

    @Test
    void physicalStorageCountUsesAuthorizedDocumentBranchCode() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        org.mockito.Mockito.when(jdbcTemplate.queryForObject(
                org.mockito.ArgumentMatchers.any(String.class),
                org.mockito.ArgumentMatchers.eq(Long.class),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(0L);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findKpis("alice", "HQ");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.atLeastOnce())
                .queryForObject(sqlCaptor.capture(), org.mockito.ArgumentMatchers.eq(Long.class),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        assertTrue(sqlCaptor.getAllValues().stream()
                .anyMatch(sql -> sql.contains("dms.vw_dashboard_authorized_document v")
                        && sql.contains("v.branch_code = ?")
                        && !sql.contains("admin_center_id")));
    }

    @Test
    void kpisUseEnhancedViewAndFilterBySelectedBranchCode() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForList(any(String.class), any(Object[].class)))
                .thenReturn(List.of(Map.of(
                        "branch_code", "BR0001",
                        "branch_name", "Branch 1",
                        "total_documents", 25,
                        "approved_documents", 20,
                        "pending_approvals", 3,
                        "expiring_30_days", 1,
                        "expired_documents", 1,
                        "due_soon_90_days", 4)));
        when(jdbcTemplate.queryForObject(
                any(String.class), eq(Long.class),
                any(), any())).thenReturn(2L);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        Map<String, Object> kpis = repository.findKpis("alice", "BR0001");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parametersCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).queryForList(sqlCaptor.capture(), parametersCaptor.capture());
        assertTrue(sqlCaptor.getValue().contains("FROM dms.vw_ui_dashboard_kpis v"));
        assertTrue(sqlCaptor.getValue().contains("AND v.branch_code = ?"));
        assertTrue(sqlCaptor.getValue().contains("v.due_soon_90_days"));
        assertArrayEquals(new Object[]{"alice", "BR0001"}, parametersCaptor.getValue());
        assertEquals("BR0001", kpis.get("branch_code"));
        assertEquals("Branch 1", kpis.get("branch_name"));
        assertEquals(4, kpis.get("due_soon_90_days"));
        assertEquals(2L, kpis.get("physical_storage_required_documents"));
    }

    @Test
    void kpisPassAllAsBranchCodeWithoutExpandingIt() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject(
                any(String.class), eq(Long.class),
                any(), any())).thenReturn(0L);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findKpis("alice", "ALL");

        ArgumentCaptor<Object[]> parametersCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).queryForList(any(String.class), parametersCaptor.capture());
        assertArrayEquals(new Object[]{"alice", "ALL"}, parametersCaptor.getValue());
    }

    @Test
    void branchListAndBranchAuthorizationUseDashboardBranchView() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject(any(String.class), eq(Boolean.class), eq("alice"), eq("BR0001")))
                .thenReturn(true);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findAdminCenters("alice");
        assertTrue(repository.isAdminCenterAssigned("alice", "BR0001"));

        ArgumentCaptor<String> listSqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(listSqlCaptor.capture(), eq("alice"));
        assertTrue(listSqlCaptor.getValue().contains("dms.vw_dashboard_user_branches"));
        assertTrue(listSqlCaptor.getValue().contains("branch_code AS admin_code"));
        assertTrue(listSqlCaptor.getValue().contains("branch_name AS admin_name"));
        assertTrue(listSqlCaptor.getValue().contains("branch_type"));

        ArgumentCaptor<String> assignmentSqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForObject(
                assignmentSqlCaptor.capture(), eq(Boolean.class), eq("alice"), eq("BR0001"));
        assertTrue(assignmentSqlCaptor.getValue().contains("dms.vw_dashboard_user_branches"));
    }

    @Test
    void dashboardMetricsUseCurrentBranchViews() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findDocumentsByType("alice", "BR0001");
        repository.findApprovalStatus("alice", "BR0001");
        repository.findExpiryStatus("alice", "BR0001");
        repository.findMyTasks("alice", "BR0001");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.times(4))
                .queryForList(sqlCaptor.capture(), any(Object[].class));
        List<String> queries = sqlCaptor.getAllValues();
        assertTrue(queries.get(0).contains("dms.vw_ui_dashboard_documents_by_type"));
        assertTrue(queries.get(1).contains("dms.vw_ui_dashboard_approval_status"));
        assertTrue(queries.get(2).contains("dms.vw_ui_dashboard_expiry_status"));
        assertTrue(queries.get(3).contains("dms.vw_ui_dashboard_my_tasks"));
        assertTrue(queries.stream().noneMatch(sql -> sql.contains("_v2")));
        assertTrue(queries.stream().allMatch(sql -> sql.contains("v.branch_code = ?")));
    }
}
