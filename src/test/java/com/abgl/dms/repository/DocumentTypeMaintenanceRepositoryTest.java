package com.abgl.dms.repository;

import com.abgl.dms.documenttype.DocumentTypeMaintenanceRecord;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentTypeMaintenanceRepositoryTest {

    @Test
    void approvedCreatePromotesWorkbenchIdentityWithoutAllocatingAnotherId() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DocumentTypeMaintenanceRepository repository =
                new DocumentTypeMaintenanceRepository(jdbcTemplate);
        DocumentTypeMaintenanceRecord pending = record("P", "INSERT", 1, "maker");
        when(jdbcTemplate.queryForObject(
                contains("FOR UPDATE"), any(RowMapper.class), any(Object[].class))).thenReturn(pending);
        when(jdbcTemplate.query(
                contains("FROM dms.document_type_master m WHERE"),
                any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        when(jdbcTemplate.query(
                contains("FROM dms.document_type_master_wb w WHERE"),
                any(RowMapper.class), any(Object[].class))).thenReturn(List.of(), List.of());
        when(jdbcTemplate.query(
                contains("FROM dms.document_type_master m WHERE"),
                any(RowMapper.class), any(Object[].class))).thenReturn(List.of(), List.of(record("A", null, 1, "maker")));
        when(jdbcTemplate.update(
                contains("INSERT INTO dms.document_type_master ("), any(Object[].class))).thenReturn(1);
        when(jdbcTemplate.update(
                contains("DELETE FROM dms.document_type_master_wb"), any(Object[].class))).thenReturn(1);

        DocumentTypeMaintenanceRecord result = repository.approve(1001, "checker", "127.0.0.1");

        assertEquals(1001L, result.documentTypeId());
        verify(jdbcTemplate).update(
                contains("INSERT INTO dms.document_type_master ("),
                any(Object[].class));
        org.mockito.ArgumentCaptor<String> sqlCaptor =
                org.mockito.ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).update(sqlCaptor.capture(), eq("checker"), eq(1001L));
        assertTrue(sqlCaptor.getValue().contains("SELECT document_type_id, document_type_code"));
        assertTrue(sqlCaptor.getValue().contains("WHEN 'D' THEN 'DAYS'"));
    }

    @Test
    void approvalOfExistingVersionArchivesBeforeUpdatingMaster() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DocumentTypeMaintenanceRepository repository =
                new DocumentTypeMaintenanceRepository(jdbcTemplate);
        DocumentTypeMaintenanceRecord pending = record("P", "UPDATE", 2, "maker");
        DocumentTypeMaintenanceRecord approved = record("A", null, 1, "maker");
        when(jdbcTemplate.queryForObject(
                contains("FOR UPDATE"), any(RowMapper.class), any(Object[].class))).thenReturn(pending);
        when(jdbcTemplate.query(
                contains("FROM dms.document_type_master m WHERE"),
                any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(approved), List.of(approved));
        when(jdbcTemplate.query(
                contains("FROM dms.document_type_master_wb w WHERE"),
                any(RowMapper.class), any(Object[].class))).thenReturn(List.of(), List.of());
        when(jdbcTemplate.update(contains("INSERT INTO dms.document_type_master_au"), any(Object[].class)))
                .thenReturn(1);
        when(jdbcTemplate.update(contains("UPDATE dms.document_type_master m"), any(Object[].class)))
                .thenReturn(1);
        when(jdbcTemplate.update(
                contains("DELETE FROM dms.document_type_master_wb"), any(Object[].class))).thenReturn(1);

        repository.approve(1001, "checker", "127.0.0.1");

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(jdbcTemplate);
        order.verify(jdbcTemplate).update(
                contains("INSERT INTO dms.document_type_master_au"), any(Object[].class));
        order.verify(jdbcTemplate).update(
                contains("UPDATE dms.document_type_master m"), any(Object[].class));
    }

    @Test
    void pendingDraftCannotBeDeleted() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DocumentTypeMaintenanceRepository repository =
                new DocumentTypeMaintenanceRepository(jdbcTemplate);
        when(jdbcTemplate.queryForObject(
                contains("FOR UPDATE"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(record("P", "INSERT", 1, "maker"));

        assertThrows(IllegalStateException.class,
                () -> repository.deleteDraft(1001, "maker", "127.0.0.1"));
        verify(jdbcTemplate, never()).update(
                contains("DELETE FROM dms.document_type_master_wb"), any(Object[].class));
    }

    private static DocumentTypeMaintenanceRecord record(
            String status, String action, int version, String submitter) {
        return new DocumentTypeMaintenanceRecord(
                1001L, null, "LEGAL_DOC", "LEGAL", "Legal document", null,
                5, "Y", null, false, "MAKER_CHECKER", false, false,
                null, null, false, null, true, status, "maker", null, null, null,
                null, null, version, submitter, null, null, null, null,
                null, null, action, "I".equals(status) || "P".equals(status) || "R".equals(status));
    }
}
