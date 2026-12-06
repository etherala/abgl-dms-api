package com.abgl.dms.repository;

import com.abgl.dms.documenttype.DocumentTypeMaintenanceInput;
import com.abgl.dms.documenttype.DocumentTypeMaintenancePage;
import com.abgl.dms.documenttype.DocumentTypeMaintenanceRecord;
import com.abgl.dms.documenttype.DocumentTypeMaintenanceSearch;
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
public class DocumentTypeMaintenanceRepository {

    private static final String WORKFLOW_TYPE = "DOCUMENT_TYPE_MAINTENANCE";

    private static final String WORKBENCH_COLUMNS = """
            w.document_type_id, NULL::bigint AS document_type_au_id,
            w.document_type_code, w.document_category, w.document_type_name, w.description,
            w.retention_period_value, w.retention_period_unit, w.master_retention_code,
            w.critical_indicator, w.approval_type, w.expiry_tracking_indicator,
            w.expiry_date_mandatory, w.advance_warning_days, w.escalation_days,
            w.physical_storage_required, w.default_storage_type, w.is_active, w.status,
            w.created_by, w.created_datetime, w.updated_by, w.updated_datetime,
            w.approved_by, w.approved_datetime, w.version, w.submitted_by,
            w.submitted_datetime, w.rejected_by, w.rejected_datetime, w.rejection_remarks,
            NULL::varchar AS archived_by, NULL::timestamptz AS archived_datetime,
            CASE WHEN EXISTS (
                SELECT 1 FROM dms.document_type_master m
                WHERE m.document_type_id = w.document_type_id
            ) THEN 'UPDATE' ELSE 'INSERT' END AS action_type
            """;

    private static final String MASTER_COLUMNS = """
            m.document_type_id, NULL::bigint AS document_type_au_id,
            m.document_type_code, m.document_category, m.document_type_name, m.description,
            m.retention_period_value,
            CASE UPPER(m.retention_period_unit)
                WHEN 'DAYS' THEN 'D' WHEN 'MONTHS' THEN 'M' WHEN 'YEARS' THEN 'Y'
                WHEN 'PERMANENT' THEN 'P' ELSE m.retention_period_unit
            END AS retention_period_unit,
            m.master_retention_code, m.critical_indicator, m.approval_type,
            m.expiry_tracking_indicator, m.expiry_date_mandatory, m.advance_warning_days,
            m.escalation_days, m.physical_storage_required, m.default_storage_type,
            m.is_active, m.status, m.created_by, m.created_datetime, m.updated_by,
            m.updated_datetime, m.approved_by, m.approved_datetime, m.version,
            NULL::varchar AS submitted_by, NULL::timestamptz AS submitted_datetime,
            NULL::varchar AS rejected_by, NULL::timestamptz AS rejected_datetime,
            NULL::varchar AS rejection_remarks, NULL::varchar AS archived_by,
            NULL::timestamptz AS archived_datetime, NULL::varchar AS action_type
            """;

    private static final String HISTORY_COLUMNS = """
            a.document_type_id, a.document_type_au_id,
            a.document_type_code, a.document_category, a.document_type_name, a.description,
            a.retention_period_value, a.retention_period_unit, a.master_retention_code,
            a.critical_indicator, a.approval_type, a.expiry_tracking_indicator,
            a.expiry_date_mandatory, a.advance_warning_days, a.escalation_days,
            a.physical_storage_required, a.default_storage_type, a.is_active, a.status,
            a.created_by, a.created_datetime, a.updated_by, a.updated_datetime,
            a.approved_by, a.approved_datetime, a.version,
            NULL::varchar AS submitted_by, NULL::timestamptz AS submitted_datetime,
            NULL::varchar AS rejected_by, NULL::timestamptz AS rejected_datetime,
            NULL::varchar AS rejection_remarks, a.archived_by, a.archived_datetime,
            NULL::varchar AS action_type
            """;

    private static final RowMapper<DocumentTypeMaintenanceRecord> WORKBENCH_MAPPER =
            (rs, rowNum) -> mapRecord(rs, true);
    private static final RowMapper<DocumentTypeMaintenanceRecord> MAIN_MAPPER =
            (rs, rowNum) -> mapRecord(rs, false);

    private final JdbcTemplate jdbcTemplate;

    public DocumentTypeMaintenanceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public DocumentTypeMaintenanceRecord createDraft(
            DocumentTypeMaintenanceInput input, String username, String ipAddress) {
        lockNaturalKey(input.documentTypeCode());
        ensureCodeAvailable(input.documentTypeCode());
        Long id = jdbcTemplate.queryForObject("""
                INSERT INTO dms.document_type_master_wb (
                    document_type_code, document_category, document_type_name, description,
                    retention_period_value, retention_period_unit, master_retention_code,
                    critical_indicator, approval_type, expiry_tracking_indicator,
                    expiry_date_mandatory, advance_warning_days, escalation_days,
                    physical_storage_required, default_storage_type, is_active, status,
                    version, created_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'I', 1, ?)
                RETURNING document_type_id
                """, Long.class, input.documentTypeCode(), input.documentCategory(),
                input.documentTypeName(), input.description(), input.retentionPeriodValue(),
                input.retentionPeriodUnit(), input.masterRetentionCode(), input.criticalIndicator(),
                input.approvalType(), input.expiryTrackingIndicator(), input.expiryDateMandatory(),
                input.advanceWarningDays(), input.escalationDays(), input.physicalStorageRequired(),
                input.defaultStorageType(), input.isActive(), username);
        if (id == null) {
            throw new IllegalStateException("Document type draft was not created");
        }
        replaceWorkbenchCollectionMappings(
                input.documentTypeCode(), input.collectionIds(), username, 1, "I", null);
        insertAudit("I", workbenchAuditCode(id), username,
                "Created document type draft", collectionRemarks(
                        "Document type saved as a draft.", input.collectionIds()), ipAddress);
        return findRecord(id);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord createEditDraft(
            long id, DocumentTypeMaintenanceInput input, String username, String ipAddress) {
        lockNaturalKey(Long.toString(id));
        DocumentTypeMaintenanceRecord approved = findMasterForUpdate(id);
        requireSameCode(approved, input);
        ensureNoWorkbench(id);
        int nextVersion = nextVersion(approved);
        insertWorkbenchFromInput(id, input, username, nextVersion, "I", null);
        replaceWorkbenchCollectionMappings(
                input.documentTypeCode(), input.collectionIds(), username, nextVersion, "I", null);
        insertAudit("U", workbenchAuditCode(id), username,
                "Created document type edit draft", collectionRemarks(
                        "Approved document type copied to a new draft.", input.collectionIds()), ipAddress);
        return findRecord(id);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord updateDraft(
            long id, DocumentTypeMaintenanceInput input, String username, String ipAddress) {
        DocumentTypeMaintenanceRecord draft = findWorkbenchForUpdate(id);
        requireEditable(draft);
        requireSameCode(draft, input);
        int updated = jdbcTemplate.update("""
                UPDATE dms.document_type_master_wb
                   SET document_category = ?, document_type_name = ?, description = ?,
                       retention_period_value = ?, retention_period_unit = ?,
                       master_retention_code = ?, critical_indicator = ?, approval_type = ?,
                       expiry_tracking_indicator = ?, expiry_date_mandatory = ?,
                       advance_warning_days = ?, escalation_days = ?, physical_storage_required = ?,
                       default_storage_type = ?, is_active = ?, status = 'I',
                       updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                       approved_by = NULL, approved_datetime = NULL,
                       submitted_by = NULL, submitted_datetime = NULL,
                       rejected_by = NULL, rejected_datetime = NULL, rejection_remarks = NULL
                 WHERE document_type_id = ? AND status IN ('I', 'R')
                """, input.documentCategory(), input.documentTypeName(), input.description(),
                input.retentionPeriodValue(), input.retentionPeriodUnit(), input.masterRetentionCode(),
                input.criticalIndicator(), input.approvalType(), input.expiryTrackingIndicator(),
                input.expiryDateMandatory(), input.advanceWarningDays(), input.escalationDays(),
                input.physicalStorageRequired(), input.defaultStorageType(), input.isActive(),
                username, id);
        requireOneRow(updated, "Document type draft was not saved");
        replaceWorkbenchCollectionMappings(
                input.documentTypeCode(), input.collectionIds(), username, draft.version(), "I", null);
        insertAudit("U", workbenchAuditCode(id), username,
                "Updated document type draft", collectionRemarks(
                        "Document type workbench record updated.", input.collectionIds()), ipAddress);
        return findRecord(id);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord submit(long id, String username, String ipAddress) {
        DocumentTypeMaintenanceRecord draft = findWorkbenchForUpdate(id);
        requireEditable(draft);
        int updated = jdbcTemplate.update("""
                UPDATE dms.document_type_master_wb
                   SET status = 'P', submitted_by = ?, submitted_datetime = CURRENT_TIMESTAMP,
                       updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                       rejected_by = NULL, rejected_datetime = NULL, rejection_remarks = NULL
                 WHERE document_type_id = ? AND status IN ('I', 'R')
                """, username, username, id);
        requireOneRow(updated, "Only an initial or rejected document type draft can be submitted");
        updateWorkbenchCollectionStatus(id, "P", username, null);
        insertAudit("P", workbenchAuditCode(id), username,
                "Submitted document type", "Document type submitted for approval.", ipAddress);
        return findRecord(id);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord updateApproved(
            long id, DocumentTypeMaintenanceInput input, String username, String ipAddress) {
        DocumentTypeMaintenanceRecord approved = findMasterForUpdate(id);
        requireSameCode(approved, input);
        ensureNoWorkbench(id);
        insertWorkbenchFromInput(id, input, username, nextVersion(approved), "P", username);
        replaceWorkbenchCollectionMappings(
                input.documentTypeCode(), input.collectionIds(), username, nextVersion(approved), "P", username);
        insertAudit("U", workbenchAuditCode(id), username,
                "Submitted document type changes", collectionRemarks(
                        "Approved document type update submitted.", input.collectionIds()), ipAddress);
        insertAudit("P", workbenchAuditCode(id), username,
                "Submitted document type", "Document type submitted for approval.", ipAddress);
        return findRecord(id);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord approve(long id, String username, String ipAddress) {
        DocumentTypeMaintenanceRecord request = findWorkbenchForUpdate(id);
        if (!"P".equals(request.status())) {
            throw new IllegalStateException("Only a pending document type can be approved");
        }
        if (request.submittedBy() == null || request.submittedBy().equalsIgnoreCase(username)) {
            throw new IllegalStateException("The submitter cannot approve their own document type");
        }

        DocumentTypeMaintenanceRecord current = findMasterForUpdateOrNull(id);
        if (current == null) {
            if (!"INSERT".equals(request.actionType())) {
                throw new IllegalStateException("Approved document type does not exist for this edit");
            }
            insertMaster(request, username);
            insertApprovedCollectionMappings(
                    request.documentTypeCode(), username, request.version(), request.collectionIds().size());
        } else {
            if (!"UPDATE".equals(request.actionType())) {
                throw new IllegalStateException("Document type already exists in master");
            }
            if (request.version() == null || request.version() != nextVersion(current)) {
                throw new IllegalStateException(
                        "Document type changed after this request was created; create a new edit draft");
            }
            archiveMaster(current, username);
            archiveApprovedCollectionMappings(
                    current.documentTypeCode(), current.version(), username);
            updateMaster(request, username);
            jdbcTemplate.update("""
                    DELETE FROM dms.doc_type_collection_mapping
                     WHERE document_type = ?
                    """, request.documentTypeCode());
            insertApprovedCollectionMappings(
                    request.documentTypeCode(), username, request.version(), request.collectionIds().size());
        }

        jdbcTemplate.update("""
                UPDATE dms.app_audit
                   SET wflow_code = ?
                 WHERE wflow_type = ? AND wflow_code = ?
                """, Long.toString(id), WORKFLOW_TYPE, workbenchAuditCode(id));
        jdbcTemplate.update("""
                DELETE FROM dms.doc_type_collection_mapping_wb
                 WHERE document_type = ?
                """, request.documentTypeCode());
        int removed = jdbcTemplate.update("""
                DELETE FROM dms.document_type_master_wb
                 WHERE document_type_id = ? AND status = 'P'
                """, id);
        requireOneRow(removed, "Approved document type request was not removed from workbench");
        insertAudit("A", Long.toString(id), username,
                "Approved document type", collectionRemarks(
                        "Document type workbench request approved.", request.collectionIds()), ipAddress);
        return findRecord(id);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord reject(
            long id, String username, String reason, String ipAddress) {
        DocumentTypeMaintenanceRecord request = findWorkbenchForUpdate(id);
        if (!"P".equals(request.status())) {
            throw new IllegalStateException("Only a pending document type can be rejected");
        }
        if (request.submittedBy() == null || request.submittedBy().equalsIgnoreCase(username)) {
            throw new IllegalStateException("The submitter cannot reject their own document type");
        }
        int updated = jdbcTemplate.update("""
                UPDATE dms.document_type_master_wb
                   SET status = 'R', rejected_by = ?, rejected_datetime = CURRENT_TIMESTAMP,
                       rejection_remarks = ?, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                 WHERE document_type_id = ? AND status = 'P'
                """, username, reason, username, id);
        requireOneRow(updated, "Document type request was not rejected");
        updateWorkbenchCollectionStatus(id, "R", username, reason);
        insertAudit("R", workbenchAuditCode(id), username,
                "Rejected document type", collectionRemarks(reason, request.collectionIds()), ipAddress);
        return findRecord(id);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord deleteDraft(long id, String username, String ipAddress) {
        DocumentTypeMaintenanceRecord draft = findWorkbenchForUpdate(id);
        if (!"I".equals(draft.status()) && !"R".equals(draft.status())) {
            throw new IllegalStateException("Only an initial or rejected document type draft can be deleted");
        }
        insertAudit("D", workbenchAuditCode(id), username,
                "Deleted document type draft", collectionRemarks(
                        "Document type workbench record deleted.", draft.collectionIds()), ipAddress);
        jdbcTemplate.update("""
                DELETE FROM dms.doc_type_collection_mapping_wb
                 WHERE document_type = ?
                """, draft.documentTypeCode());
        int deleted = jdbcTemplate.update("""
                DELETE FROM dms.document_type_master_wb
                 WHERE document_type_id = ? AND status IN ('I', 'R')
                """, id);
        requireOneRow(deleted, "Document type draft was not deleted");
        return deletedDraft(draft);
    }

    public DocumentTypeMaintenanceRecord findRecord(long id) {
        DocumentTypeMaintenanceRecord workbench = findWorkbenchOrNull(id);
        if (workbench != null) {
            return workbench;
        }
        DocumentTypeMaintenanceRecord master = findMaster(id);
        if (master == null) {
            throw new IllegalArgumentException("Document type not found");
        }
        return master;
    }

    public DocumentTypeMaintenanceRecord findApprovedRecord(long id) {
        DocumentTypeMaintenanceRecord record = findMaster(id);
        if (record == null) {
            throw new IllegalArgumentException("Approved document type not found");
        }
        return record;
    }

    public DocumentTypeMaintenanceRecord findWorkbench(long id) {
        DocumentTypeMaintenanceRecord record = findWorkbenchOrNull(id);
        if (record == null) {
            throw new IllegalArgumentException("Document type workbench record not found");
        }
        return record;
    }

    public List<DocumentTypeMaintenanceRecord> findHistory(long id) {
        List<DocumentTypeMaintenanceRecord> history = jdbcTemplate.query("""
                SELECT %s
                  FROM dms.document_type_master_au a
                 WHERE a.document_type_id = ?
                 ORDER BY a.version DESC, a.document_type_au_id DESC
                """.formatted(HISTORY_COLUMNS), MAIN_MAPPER, id);
        return history.stream()
                .map(record -> withCollectionIds(record, CollectionSource.ARCHIVE))
                .toList();
    }

    public DocumentTypeMaintenancePage search(
            DocumentTypeMaintenanceSearch search, int page, int size) {
        String source = "A".equals(search.status())
                ? "SELECT " + MASTER_COLUMNS + " FROM dms.document_type_master m"
                : """
                    SELECT %s FROM dms.document_type_master_wb w
                    UNION ALL
                    SELECT %s FROM dms.document_type_master m
                     WHERE NOT EXISTS (
                         SELECT 1 FROM dms.document_type_master_wb w
                          WHERE w.document_type_id = m.document_type_id
                     )
                    """.formatted(WORKBENCH_COLUMNS, MASTER_COLUMNS);
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        List<Object> parameters = new ArrayList<>();
        addLike(where, parameters, "document_type_code", search.documentTypeCode());
        addLike(where, parameters, "document_category", search.documentCategory());
        addLike(where, parameters, "document_type_name", search.documentTypeName());
        if (search.status() != null) {
            where.append(" AND status = ?");
            parameters.add(search.status());
        }
        if (search.isActive() != null) {
            where.append(" AND is_active = ?");
            parameters.add(search.isActive());
        }
        String cte = "WITH document_types AS (" + source + ") ";
        Long total = jdbcTemplate.queryForObject(
                cte + "SELECT COUNT(*) FROM document_types" + where, Long.class, parameters.toArray());
        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(size);
        pageParameters.add((long) page * size);
        List<DocumentTypeMaintenanceRecord> items = jdbcTemplate.query(
                cte + "SELECT * FROM document_types" + where
                        + " ORDER BY document_type_code, document_type_id LIMIT ? OFFSET ?",
                MAIN_MAPPER, pageParameters.toArray());
        items = items.stream().map(record -> withCollectionIds(
                record, record.workbench() ? CollectionSource.WORKBENCH : CollectionSource.MASTER)).toList();
        return new DocumentTypeMaintenancePage(items, Objects.requireNonNull(total), page, size);
    }

    public List<DocumentTypeMaintenanceRecord> findPending() {
        List<DocumentTypeMaintenanceRecord> pending = jdbcTemplate.query("""
                SELECT %s
                  FROM dms.document_type_master_wb w
                 WHERE w.status = 'P'
                 ORDER BY w.submitted_datetime, w.document_type_code
                """.formatted(WORKBENCH_COLUMNS), WORKBENCH_MAPPER);
        return pending.stream()
                .map(record -> withCollectionIds(record, CollectionSource.WORKBENCH))
                .toList();
    }

    private void insertWorkbenchFromInput(
            long id, DocumentTypeMaintenanceInput input, String username, int version,
            String status, String submitter) {
        String submittedDatetime = "P".equals(status) ? "CURRENT_TIMESTAMP" : "NULL";
        jdbcTemplate.update("""
                INSERT INTO dms.document_type_master_wb (
                    document_type_id, document_type_code, document_category, document_type_name,
                    description, retention_period_value, retention_period_unit, master_retention_code,
                    critical_indicator, approval_type, expiry_tracking_indicator, expiry_date_mandatory,
                    advance_warning_days, escalation_days, physical_storage_required, default_storage_type,
                    is_active, status, version, created_by, submitted_by, submitted_datetime
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                          ?, ?, ?, %s)
                """.formatted(submittedDatetime), id, input.documentTypeCode(), input.documentCategory(), input.documentTypeName(),
                input.description(), input.retentionPeriodValue(), input.retentionPeriodUnit(),
                input.masterRetentionCode(), input.criticalIndicator(), input.approvalType(),
                input.expiryTrackingIndicator(), input.expiryDateMandatory(), input.advanceWarningDays(),
                input.escalationDays(), input.physicalStorageRequired(), input.defaultStorageType(),
                input.isActive(), status, version, username, submitter);
    }

    private void replaceWorkbenchCollectionMappings(
            String documentTypeCode, List<String> collectionIds, String username,
            int version, String status, String submitter) {
        List<String> selected = collectionIds == null ? List.of() : collectionIds.stream().distinct().toList();
        if (selected.isEmpty()) {
            jdbcTemplate.update("""
                    DELETE FROM dms.doc_type_collection_mapping_wb
                     WHERE document_type = ?
                    """, documentTypeCode);
        } else {
            String placeholders = String.join(",", java.util.Collections.nCopies(selected.size(), "?"));
            List<Object> parameters = new ArrayList<>();
            parameters.add(documentTypeCode);
            parameters.addAll(selected);
            jdbcTemplate.update("""
                    DELETE FROM dms.doc_type_collection_mapping_wb
                     WHERE document_type = ?
                       AND collection_id NOT IN (%s)
                    """.formatted(placeholders), parameters.toArray());
        }

        String submittedDatetime = "P".equals(status) ? "CURRENT_TIMESTAMP" : "NULL";
        for (String collectionId : selected) {
            int affected = jdbcTemplate.update("""
                    INSERT INTO dms.doc_type_collection_mapping_wb (
                        collection_id, document_type, is_active, created_by, version, status,
                        submitted_by, submitted_datetime
                    ) VALUES (?, ?, TRUE, ?, ?, ?, ?,
                              %s)
                    ON CONFLICT (collection_id, document_type) DO UPDATE
                       SET is_active = TRUE, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                           version = EXCLUDED.version, status = EXCLUDED.status,
                           submitted_by = EXCLUDED.submitted_by,
                           submitted_datetime = EXCLUDED.submitted_datetime,
                           rejected_by = NULL, rejected_datetime = NULL, rejection_remarks = NULL
                    """.formatted(submittedDatetime), collectionId, documentTypeCode, username,
                    version, status, submitter, username);
            requireOneRow(affected, "Document type collection draft mapping was not saved");
        }
    }

    private void updateWorkbenchCollectionStatus(
            long id, String status, String username, String rejectionRemarks) {
        DocumentTypeMaintenanceRecord record = findWorkbenchForUpdate(id);
        if ("R".equals(status)) {
            jdbcTemplate.update("""
                    UPDATE dms.doc_type_collection_mapping_wb
                       SET status = 'R', rejected_by = ?, rejected_datetime = CURRENT_TIMESTAMP,
                           rejection_remarks = ?, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                     WHERE document_type = ?
                    """, username, rejectionRemarks, username, record.documentTypeCode());
        } else {
            jdbcTemplate.update("""
                    UPDATE dms.doc_type_collection_mapping_wb
                       SET status = 'P', submitted_by = ?, submitted_datetime = CURRENT_TIMESTAMP,
                           updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                           rejected_by = NULL, rejected_datetime = NULL, rejection_remarks = NULL
                     WHERE document_type = ?
                    """, username, username, record.documentTypeCode());
        }
    }

    private void insertApprovedCollectionMappings(
            String documentTypeCode, String approver, Integer version, int expectedCount) {
        int inserted = jdbcTemplate.update("""
                INSERT INTO dms.doc_type_collection_mapping (
                    collection_id, document_type, is_active, created_by, created_datetime,
                    updated_by, updated_datetime, approved_by, approved_datetime, version
                )
                SELECT collection_id, document_type, is_active, created_by, created_datetime,
                       updated_by, updated_datetime, ?, CURRENT_TIMESTAMP, ?
                  FROM dms.doc_type_collection_mapping_wb
                 WHERE document_type = ? AND status = 'P'
                """, approver, version, documentTypeCode);
        if (inserted != expectedCount) {
            throw new IllegalStateException(
                    "Approved document type collection mappings were not promoted: expected "
                            + expectedCount + ", inserted " + inserted);
        }
    }

    private void archiveApprovedCollectionMappings(
            String documentTypeCode, Integer version, String archiver) {
        jdbcTemplate.update("""
                INSERT INTO dms.doc_type_collection_mapping_au (
                    collection_id, document_type, is_active, created_by, created_datetime,
                    updated_by, updated_datetime, approved_by, approved_datetime, version,
                    archived_by
                )
                SELECT collection_id, document_type, is_active, created_by, created_datetime,
                       updated_by, updated_datetime, approved_by, approved_datetime,
                       COALESCE(version, ?), ?
                  FROM dms.doc_type_collection_mapping
                 WHERE document_type = ?
                """, version, archiver, documentTypeCode);
    }

    private DocumentTypeMaintenanceRecord withCollectionIds(
            DocumentTypeMaintenanceRecord record, CollectionSource source) {
        List<String> collectionIds;
        if (source == CollectionSource.ARCHIVE) {
            collectionIds = jdbcTemplate.queryForList("""
                    SELECT collection_id
                      FROM dms.doc_type_collection_mapping_au
                     WHERE document_type = ? AND version = ? AND is_active = TRUE
                     ORDER BY collection_id
                    """, String.class, record.documentTypeCode(), record.version());
        } else if (source == CollectionSource.WORKBENCH) {
            collectionIds = jdbcTemplate.queryForList("""
                    SELECT collection_id
                      FROM dms.doc_type_collection_mapping_wb
                     WHERE document_type = ? AND is_active = TRUE
                     ORDER BY collection_id
                    """, String.class, record.documentTypeCode());
        } else {
            collectionIds = jdbcTemplate.queryForList("""
                    SELECT collection_id
                      FROM dms.doc_type_collection_mapping
                     WHERE document_type = ? AND is_active = TRUE
                     ORDER BY collection_id
                    """, String.class, record.documentTypeCode());
        }
        return new DocumentTypeMaintenanceRecord(
                record.documentTypeId(), record.documentTypeAuId(), record.documentTypeCode(),
                record.documentCategory(), record.documentTypeName(), record.description(),
                record.retentionPeriodValue(), record.retentionPeriodUnit(), record.masterRetentionCode(),
                record.criticalIndicator(), record.approvalType(), record.expiryTrackingIndicator(),
                record.expiryDateMandatory(), record.advanceWarningDays(), record.escalationDays(),
                record.physicalStorageRequired(), record.defaultStorageType(), record.isActive(),
                record.status(), record.createdBy(), record.createdDatetime(), record.updatedBy(),
                record.updatedDatetime(), record.approvedBy(), record.approvedDatetime(), record.version(),
                record.submittedBy(), record.submittedDatetime(), record.rejectedBy(), record.rejectedDatetime(),
                record.rejectionRemarks(), record.archivedBy(), record.archivedDatetime(), record.actionType(),
                record.workbench(), collectionIds);
    }

    private static String collectionRemarks(String message, List<String> collectionIds) {
        if (collectionIds == null || collectionIds.isEmpty()) {
            return message + " Collections: none.";
        }
        return message + " Collections: " + String.join(", ", collectionIds) + ".";
    }

    private enum CollectionSource {
        WORKBENCH,
        MASTER,
        ARCHIVE
    }

    private void insertMaster(DocumentTypeMaintenanceRecord request, String approver) {
        int inserted = jdbcTemplate.update("""
                INSERT INTO dms.document_type_master (
                    document_type_id, document_type_code, document_category, document_type_name,
                    description, retention_period_value, retention_period_unit, master_retention_code,
                    critical_indicator, approval_type, expiry_tracking_indicator, expiry_date_mandatory,
                    advance_warning_days, escalation_days, physical_storage_required, default_storage_type,
                    is_active, status, version, created_by, created_datetime, approved_by, approved_datetime
                )
                SELECT document_type_id, document_type_code, document_category, document_type_name,
                       description, retention_period_value,
                       CASE retention_period_unit
                           WHEN 'D' THEN 'DAYS' WHEN 'M' THEN 'MONTHS'
                           WHEN 'Y' THEN 'YEARS' WHEN 'P' THEN 'PERMANENT'
                           ELSE retention_period_unit
                       END,
                       master_retention_code, critical_indicator, approval_type,
                       expiry_tracking_indicator, expiry_date_mandatory, advance_warning_days,
                       escalation_days, physical_storage_required, default_storage_type,
                       is_active, 'A', version, created_by, created_datetime, ?, CURRENT_TIMESTAMP
                  FROM dms.document_type_master_wb
                 WHERE document_type_id = ?
                """, approver, request.documentTypeId());
        requireOneRow(inserted, "Approved document type was not inserted into master");
    }

    private void archiveMaster(DocumentTypeMaintenanceRecord current, String archiver) {
        int archived = jdbcTemplate.update("""
                INSERT INTO dms.document_type_master_au (
                    document_type_id, version, document_type_code, document_category, document_type_name,
                    description, retention_period_value, retention_period_unit, master_retention_code,
                    critical_indicator, approval_type, expiry_tracking_indicator, expiry_date_mandatory,
                    advance_warning_days, escalation_days, physical_storage_required, default_storage_type,
                    is_active, status, created_by, created_datetime, updated_by, updated_datetime,
                    approved_by, approved_datetime, archived_by
                )
                SELECT document_type_id, version, document_type_code, document_category, document_type_name,
                       description, retention_period_value,
                       CASE UPPER(retention_period_unit)
                           WHEN 'DAYS' THEN 'D' WHEN 'MONTHS' THEN 'M'
                           WHEN 'YEARS' THEN 'Y' WHEN 'PERMANENT' THEN 'P'
                           ELSE retention_period_unit
                       END,
                       master_retention_code, critical_indicator, approval_type,
                       expiry_tracking_indicator, expiry_date_mandatory, advance_warning_days,
                       escalation_days, physical_storage_required, default_storage_type,
                       is_active, status, created_by, created_datetime, updated_by, updated_datetime,
                       approved_by, approved_datetime, ?
                  FROM dms.document_type_master
                 WHERE document_type_id = ?
                """, archiver, current.documentTypeId());
        requireOneRow(archived, "Previously approved document type was not archived");
    }

    private void updateMaster(DocumentTypeMaintenanceRecord request, String approver) {
        int updated = jdbcTemplate.update("""
                UPDATE dms.document_type_master m
                   SET document_category = w.document_category,
                       document_type_name = w.document_type_name, description = w.description,
                       retention_period_value = w.retention_period_value,
                       retention_period_unit = CASE w.retention_period_unit
                           WHEN 'D' THEN 'DAYS' WHEN 'M' THEN 'MONTHS'
                           WHEN 'Y' THEN 'YEARS' WHEN 'P' THEN 'PERMANENT'
                           ELSE w.retention_period_unit
                       END,
                       master_retention_code = w.master_retention_code,
                       critical_indicator = w.critical_indicator, approval_type = w.approval_type,
                       expiry_tracking_indicator = w.expiry_tracking_indicator,
                       expiry_date_mandatory = w.expiry_date_mandatory,
                       advance_warning_days = w.advance_warning_days,
                       escalation_days = w.escalation_days,
                       physical_storage_required = w.physical_storage_required,
                       default_storage_type = w.default_storage_type, is_active = w.is_active,
                       status = 'A', version = w.version, approved_by = ?,
                       approved_datetime = CURRENT_TIMESTAMP,
                       updated_by = COALESCE(w.updated_by, w.created_by),
                       updated_datetime = CURRENT_TIMESTAMP
                  FROM dms.document_type_master_wb w
                 WHERE m.document_type_id = w.document_type_id
                   AND m.document_type_id = ? AND w.status = 'P'
                """, approver, request.documentTypeId());
        requireOneRow(updated, "Document type master was not updated");
    }

    private DocumentTypeMaintenanceRecord findWorkbenchForUpdate(long id) {
        try {
            return withCollectionIds(jdbcTemplate.queryForObject(
                    "SELECT " + WORKBENCH_COLUMNS
                            + " FROM dms.document_type_master_wb w WHERE w.document_type_id = ? FOR UPDATE",
                    WORKBENCH_MAPPER, id), CollectionSource.WORKBENCH);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Document type workbench record not found");
        }
    }

    private DocumentTypeMaintenanceRecord findWorkbenchOrNull(long id) {
        List<DocumentTypeMaintenanceRecord> records = jdbcTemplate.query(
                "SELECT " + WORKBENCH_COLUMNS
                        + " FROM dms.document_type_master_wb w WHERE w.document_type_id = ?",
                WORKBENCH_MAPPER, id);
        return records.isEmpty() ? null
                : withCollectionIds(records.getFirst(), CollectionSource.WORKBENCH);
    }

    private DocumentTypeMaintenanceRecord findMasterForUpdate(long id) {
        try {
            return withCollectionIds(jdbcTemplate.queryForObject(
                    "SELECT " + MASTER_COLUMNS
                            + " FROM dms.document_type_master m WHERE m.document_type_id = ? FOR UPDATE",
                    MAIN_MAPPER, id), CollectionSource.MASTER);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Approved document type not found");
        }
    }

    private DocumentTypeMaintenanceRecord findMasterForUpdateOrNull(long id) {
        List<DocumentTypeMaintenanceRecord> records = jdbcTemplate.query(
                "SELECT " + MASTER_COLUMNS
                        + " FROM dms.document_type_master m WHERE m.document_type_id = ? FOR UPDATE",
                MAIN_MAPPER, id);
        return records.isEmpty() ? null
                : withCollectionIds(records.getFirst(), CollectionSource.MASTER);
    }

    private DocumentTypeMaintenanceRecord findMaster(long id) {
        List<DocumentTypeMaintenanceRecord> records = jdbcTemplate.query(
                "SELECT " + MASTER_COLUMNS
                        + " FROM dms.document_type_master m WHERE m.document_type_id = ?",
                MAIN_MAPPER, id);
        return records.isEmpty() ? null
                : withCollectionIds(records.getFirst(), CollectionSource.MASTER);
    }

    private void ensureCodeAvailable(String code) {
        Boolean exists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM dms.document_type_master
                     WHERE LOWER(document_type_code) = LOWER(?)
                    UNION ALL
                    SELECT 1 FROM dms.document_type_master_wb
                     WHERE LOWER(document_type_code) = LOWER(?)
                )
                """, Boolean.class, code, code);
        if (Boolean.TRUE.equals(exists)) {
            throw new IllegalStateException("document_type_code is already in use");
        }
    }

    private void ensureNoWorkbench(long id) {
        Boolean exists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM dms.document_type_master_wb WHERE document_type_id = ?
                )
                """, Boolean.class, id);
        if (Boolean.TRUE.equals(exists)) {
            throw new IllegalStateException("A document type workbench request already exists");
        }
    }

    private void lockNaturalKey(String key) {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement =
                         connection.prepareStatement("SELECT pg_advisory_xact_lock(hashtext(?))")) {
                statement.setString(1, "document-type-maintenance:" + key.toLowerCase(Locale.ROOT));
                statement.execute();
            }
            return null;
        });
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

    private static DocumentTypeMaintenanceRecord mapRecord(ResultSet rs, boolean workbench)
            throws SQLException {
        boolean isWorkbench = workbench || rs.getString("action_type") != null;
        return new DocumentTypeMaintenanceRecord(
                rs.getLong("document_type_id"),
                getNullableLong(rs, "document_type_au_id"),
                rs.getString("document_type_code"), rs.getString("document_category"),
                rs.getString("document_type_name"), rs.getString("description"),
                (Integer) rs.getObject("retention_period_value"), rs.getString("retention_period_unit"),
                rs.getString("master_retention_code"), rs.getBoolean("critical_indicator"),
                rs.getString("approval_type"), rs.getBoolean("expiry_tracking_indicator"),
                rs.getBoolean("expiry_date_mandatory"),
                (Integer) rs.getObject("advance_warning_days"),
                (Integer) rs.getObject("escalation_days"),
                rs.getBoolean("physical_storage_required"), rs.getString("default_storage_type"),
                rs.getBoolean("is_active"), rs.getString("status"), rs.getString("created_by"),
                rs.getObject("created_datetime", OffsetDateTime.class), rs.getString("updated_by"),
                rs.getObject("updated_datetime", OffsetDateTime.class), rs.getString("approved_by"),
                rs.getObject("approved_datetime", OffsetDateTime.class), (Integer) rs.getObject("version"),
                rs.getString("submitted_by"), rs.getObject("submitted_datetime", OffsetDateTime.class),
                rs.getString("rejected_by"), rs.getObject("rejected_datetime", OffsetDateTime.class),
                rs.getString("rejection_remarks"), rs.getString("archived_by"),
                rs.getObject("archived_datetime", OffsetDateTime.class), rs.getString("action_type"),
                isWorkbench, List.of());
    }

    private static Long getNullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static void addLike(StringBuilder where, List<Object> parameters, String column, String value) {
        if (value != null && !value.isBlank()) {
            where.append(" AND LOWER(").append(column).append(") LIKE LOWER(?)");
            parameters.add("%" + value.trim() + "%");
        }
    }

    private void requireSameCode(DocumentTypeMaintenanceRecord current, DocumentTypeMaintenanceInput input) {
        if (!current.documentTypeCode().equals(input.documentTypeCode())) {
            throw new IllegalStateException("document_type_code cannot be changed for an existing record");
        }
    }

    private static void requireEditable(DocumentTypeMaintenanceRecord record) {
        if (!"I".equals(record.status()) && !"R".equals(record.status())) {
            throw new IllegalStateException("Only an initial or rejected document type draft can be edited");
        }
    }

    private static int nextVersion(DocumentTypeMaintenanceRecord record) {
        if (record.version() == null || record.version() < 1) {
            throw new IllegalStateException("Approved document type version is missing");
        }
        return Math.addExact(record.version(), 1);
    }

    private static DocumentTypeMaintenanceRecord deletedDraft(DocumentTypeMaintenanceRecord draft) {
        return new DocumentTypeMaintenanceRecord(
                draft.documentTypeId(), draft.documentTypeAuId(), draft.documentTypeCode(),
                draft.documentCategory(), draft.documentTypeName(), draft.description(),
                draft.retentionPeriodValue(), draft.retentionPeriodUnit(), draft.masterRetentionCode(),
                draft.criticalIndicator(), draft.approvalType(), draft.expiryTrackingIndicator(),
                draft.expiryDateMandatory(), draft.advanceWarningDays(), draft.escalationDays(),
                draft.physicalStorageRequired(), draft.defaultStorageType(), draft.isActive(), "D",
                draft.createdBy(), draft.createdDatetime(), draft.updatedBy(), draft.updatedDatetime(),
                draft.approvedBy(), draft.approvedDatetime(), draft.version(), draft.submittedBy(),
                draft.submittedDatetime(), draft.rejectedBy(), draft.rejectedDatetime(),
                draft.rejectionRemarks(), draft.archivedBy(), draft.archivedDatetime(), "DELETE", true,
                draft.collectionIds());
    }

    private static void requireOneRow(int count, String message) {
        if (count != 1) {
            throw new IllegalStateException(message);
        }
    }

    private static String workbenchAuditCode(long id) {
        return "WB:" + id;
    }
}
