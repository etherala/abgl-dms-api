package com.abgl.dms.dashboard;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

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
    void refreshInfoContainsSpacedAndExistsClause() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findRefreshInfo("alice", "HQ");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(sqlCaptor.capture(), any(Object[].class));
        assertTrue(sqlCaptor.getValue().contains(" AND EXISTS ("));
        assertFalse(sqlCaptor.getValue().contains("ANDEXISTS"));
    }

    @Test
    void physicalStorageCountContainsSpacedAndExistsClause() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        org.mockito.Mockito.when(jdbcTemplate.queryForObject(
                org.mockito.ArgumentMatchers.any(String.class),
                org.mockito.ArgumentMatchers.eq(Long.class),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(0L);
        DashboardRepository repository = new DashboardRepository(jdbcTemplate);

        repository.findKpis("alice", "HQ");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.atLeastOnce())
                .queryForObject(sqlCaptor.capture(), org.mockito.ArgumentMatchers.eq(Long.class),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        assertTrue(sqlCaptor.getAllValues().stream()
                .anyMatch(sql -> sql.contains(" AND EXISTS (")
                        && !sql.contains("ANDEXISTS")));
    }
}
