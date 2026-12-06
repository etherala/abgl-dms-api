package com.abgl.dms.repository;

import com.abgl.dms.documenttype.DocumentTypeMaintenanceRecord;
import com.abgl.dms.documenttype.DocumentTypeMaintenanceInput;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentTypeMaintenanceRepositoryTest {

    @Test
    void createsOneWorkbenchMappingRowForEachSelectedCollection() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DocumentTypeMaintenanceRepository repository =
                new DocumentTypeMaintenanceRepository(jdbcTemplate);
        when(jdbcTemplate.queryForObject(
                contains("SELECT EXISTS"), eq(Boolean.class), any(Object[].class))).thenReturn(false);
        when(jdbcTemplate.queryForObject(
                contains("RETURNING document_type_id"), eq(Long.class), any(Object[].class))).thenReturn(1001L);
        when(jdbcTemplate.query(
                contains("FROM dms.document_type_master_wb w WHERE w.document_type_id = ?"),
                any(RowMapper.class), any(Object[].class))).thenReturn(List.of(record("I", "INSERT", 1, "maker")));
        when(jdbcTemplate.queryForList(
                contains("FROM dms.doc_type_collection_mapping_wb"),
                eq(String.class), any(Object[].class))).thenReturn(List.of("AUDIT", "LOAN"));
        when(jdbcTemplate.update(
                contains("INSERT INTO dms.doc_type_collection_mapping_wb ("), any(Object[].class))).thenReturn(1);

        DocumentTypeMaintenanceRecord result = repository.createDraft(
                input(List.of("AUDIT", "LOAN")), "maker", "127.0.0.1");

        assertEquals(1001L, result.documentTypeId());
        assertEquals(List.of("AUDIT", "LOAN"), result.collectionIds());
        org.mockito.ArgumentCaptor<Object[]> arguments =
                org.mockito.ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate, times(2)).update(
                contains("INSERT INTO dms.doc_type_collection_mapping_wb ("), arguments.capture());
        assertEquals("AUDIT", arguments.getAllValues().get(0)[0]);
        assertEquals("LEGAL_DOC", arguments.getAllValues().get(0)[1]);
        assertEquals("LOAN", arguments.getAllValues().get(1)[0]);
        assertEquals("LEGAL_DOC", arguments.getAllValues().get(1)[1]);
        assertEquals(7, arguments.getAllValues().get(0).length);

        verify(jdbcTemplate, times(2)).update(
                argThat(sql -> sql.contains("INSERT INTO dms.doc_type_collection_mapping_wb (")
                        && sql.contains("NULL)")
                        && !sql.contains("CASE WHEN")),
                any(Object[].class));
    }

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
        when(jdbcTemplate.queryForList(
                contains("FROM dms.doc_type_collection_mapping_wb"),
                eq(String.class), any(Object[].class))).thenReturn(List.of("AUDIT", "LOAN"));
        when(jdbcTemplate.update(
                contains("INSERT INTO dms.document_type_master ("), any(Object[].class))).thenReturn(1);
        when(jdbcTemplate.update(
                contains("INSERT INTO dms.doc_type_collection_mapping ("), any(Object[].class))).thenReturn(2);
        when(jdbcTemplate.update(
                contains("DELETE FROM dms.document_type_master_wb"), any(Object[].class))).thenReturn(1);

        DocumentTypeMaintenanceRecord result = repository.approve(1001, "checker", "127.0.0.1");

        assertEquals(1001L, result.documentTypeId());
        verify(jdbcTemplate).update(
                contains("INSERT INTO dms.document_type_master ("),
                any(Object[].class));
        org.mockito.ArgumentCaptor<Object[]> mappingArguments =
                org.mockito.ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(
                contains("INSERT INTO dms.doc_type_collection_mapping ("),
                mappingArguments.capture());
        assertEquals("checker", mappingArguments.getValue()[0]);
        assertEquals(1, mappingArguments.getValue()[1]);
        assertEquals("LEGAL_DOC", mappingArguments.getValue()[2]);
        verify(jdbcTemplate).update(
                contains("DELETE FROM dms.doc_type_collection_mapping_wb"), any(Object[].class));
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
        when(jdbcTemplate.queryForList(
                contains("FROM dms.doc_type_collection_mapping_wb"),
                eq(String.class), any(Object[].class))).thenReturn(List.of("AUDIT", "LOAN"));
        when(jdbcTemplate.update(contains("INSERT INTO dms.document_type_master_au"), any(Object[].class)))
                .thenReturn(1);
        when(jdbcTemplate.update(contains("UPDATE dms.document_type_master m"), any(Object[].class)))
                .thenReturn(1);
        when(jdbcTemplate.update(
                contains("INSERT INTO dms.doc_type_collection_mapping ("), any(Object[].class))).thenReturn(2);
        when(jdbcTemplate.update(
                contains("DELETE FROM dms.document_type_master_wb"), any(Object[].class))).thenReturn(1);

        repository.approve(1001, "checker", "127.0.0.1");

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(jdbcTemplate);
        order.verify(jdbcTemplate).update(
                contains("INSERT INTO dms.document_type_master_au"), any(Object[].class));
        order.verify(jdbcTemplate).update(
                contains("INSERT INTO dms.doc_type_collection_mapping_au"), any(Object[].class));
        order.verify(jdbcTemplate).update(
                contains("UPDATE dms.document_type_master m"), any(Object[].class));
        order.verify(jdbcTemplate).update(
                contains("DELETE FROM dms.doc_type_collection_mapping"), any(Object[].class));
        order.verify(jdbcTemplate).update(
                contains("INSERT INTO dms.doc_type_collection_mapping ("), any(Object[].class));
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
                null, null, action, "I".equals(status) || "P".equals(status) || "R".equals(status),
                List.of("AUDIT", "LOAN"));
    }

    private static DocumentTypeMaintenanceInput input(List<String> collectionIds) {
        return new DocumentTypeMaintenanceInput(
                "LEGAL_DOC", "LEGAL", "Legal document", null,
                5, "Y", null, false, "MAKER_CHECKER", false, false,
                null, null, false, null, true, collectionIds);
    }
}
