package com.abgl.dms.repository;

import com.abgl.dms.vaultworkflow.VaultWorkflowDocumentInput;
import com.abgl.dms.vaultworkflow.VaultWorkflowInput;
import com.abgl.dms.vaultworkflow.VaultWorkflowItem;
import com.abgl.dms.vaultworkflow.VaultWorkflowPage;
import com.abgl.dms.vaultworkflow.VaultWorkflowRecord;
import com.abgl.dms.vaultworkflow.VaultWorkflowSearch;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;

@Repository
public class VaultWorkflowRepository {

    private static final String WORKFLOW_AUDIT_TYPE = "VAULT_WORKFLOW";
    private static final String DOCUMENT_AUDIT_TYPE = "VAULT_DOCUMENT";
    private static final Set<String> TYPES = Set.of("RTV", "RFV", "RTVR", "TFV", "ITRFV", "ETRFV");
    private static final String WORKFLOW_COLUMNS = """
            workflow_id, workflow_code, workflow_type, workflow_description, source_vault_id,
            destination_vault_id, workflow_status, total_documents, requested_by, requested_datetime,
            submitted_by, submitted_datetime, approved_by, approved_datetime, rejected_by,
            rejected_datetime, rejection_remarks, cancelled_by, cancelled_datetime,
            cancellation_remarks, remarks, source_organization_code, destination_organization_code,
            created_by, created_datetime, updated_by, updated_datetime
            """;
    private static final String ITEM_COLUMNS = """
            vault_document_wb_id, image_id, image_version, workflow_type, action_type,
            source_vault_id, vault_date, vault_recorded_by, destination_vault_id, document_status,
            retrieval_datetime, expected_return_datetime, retrieved_by, retrieval_purpose,
            return_datetime, returned_by, return_condition, return_remarks, termination_datetime,
            termination_reason, termination_method, source_organization_code,
            destination_organization_code, transfer_datetime, transfer_reference, receiving_officer,
            received_datetime, transfer_remarks, remarks, workflow_status, created_by, created_datetime,
            approved_by, approved_datetime, rejected_by, rejected_datetime, rejection_remarks
            """;

    private final JdbcTemplate jdbcTemplate;

    public VaultWorkflowRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public VaultWorkflowPage search(VaultWorkflowSearch search) {
        int page = search.page() == null ? 0 : search.page();
        int size = search.size() == null ? 25 : search.size();
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> parameters = new ArrayList<>();
        addLike(where, parameters, "workflow_code", search.workflowCode());
        addLike(where, parameters, "workflow_type", search.workflowType());
        addLike(where, parameters, "requested_by", search.requestedBy());
        List<String> statuses = search.statuses() == null || search.statuses().isEmpty()
                ? List.of("D", "P", "R", "A")
                : search.statuses().stream().map(value -> value.toUpperCase(Locale.ROOT)).distinct().toList();
        if (statuses.stream().anyMatch(value -> !Set.of("D", "P", "R", "A", "X").contains(value))) {
            throw new IllegalArgumentException("Unsupported vault workflow status");
        }
        where.append(" AND workflow_status IN (")
                .append(String.join(",", java.util.Collections.nCopies(statuses.size(), "?")))
                .append(')');
        parameters.addAll(statuses);

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dms.vault_workflow_mst" + where, Long.class, parameters.toArray());
        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(size);
        pageParameters.add((long) page * size);
        List<VaultWorkflowRecord> workflows = jdbcTemplate.query(
                "SELECT " + WORKFLOW_COLUMNS + " FROM dms.vault_workflow_mst" + where
                        + " ORDER BY requested_datetime DESC, workflow_id DESC LIMIT ? OFFSET ?",
                this::mapWorkflow, pageParameters.toArray());
        return new VaultWorkflowPage(
                workflows.stream().map(this::withItems).toList(), total == null ? 0 : total, page, size);
    }

    public VaultWorkflowRecord find(long id) {
        List<VaultWorkflowRecord> records = jdbcTemplate.query(
                "SELECT " + WORKFLOW_COLUMNS + " FROM dms.vault_workflow_mst WHERE workflow_id = ?",
                this::mapWorkflow, id);
        if (records.isEmpty()) throw new NoSuchElementException("Vault workflow not found");
        return withItems(records.getFirst());
    }

    @Transactional
    public VaultWorkflowRecord createDraft(VaultWorkflowInput input, String username, String ipAddress) {
        String type = normalizeType(input.workflowType());
        validateInput(type, input, false);
        String code = "VW-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase(Locale.ROOT);
        List<Long> sources = validateDocuments(input, type, username, null);
        Long headerSource = commonSource(sources);
        validateDestination(type, input.destinationVaultId(), false);
        Long workflowId = jdbcTemplate.queryForObject("""
                INSERT INTO dms.vault_workflow_mst (
                    workflow_code, workflow_type, workflow_description, source_vault_id,
                    destination_vault_id, workflow_status, total_documents, requested_by, remarks,
                    source_organization_code, destination_organization_code, created_by
                ) VALUES (?, ?, ?, ?, ?, 'D', ?, ?, ?, ?, ?, ?)
                RETURNING workflow_id
                """, Long.class, code, type, clean(input.workflowDescription()), headerSource,
                input.destinationVaultId(), input.documents().size(), username, clean(input.remarks()),
                commonSourceOrganization(input), clean(input.destinationOrganizationCode()), username);
        if (workflowId == null) throw new IllegalStateException("Vault workflow was not created");
        insertItems(workflowId, input, type, "D", username);
        auditInput(workflowId, code, type, input.documents(), username, "I",
                "Saved vault workflow draft", clean(input.remarks()), ipAddress);
        return find(workflowId);
    }

    @Transactional
    public VaultWorkflowRecord updateDraft(long id, VaultWorkflowInput input, String username, String ipAddress) {
        VaultWorkflowRecord before = findForUpdate(id);
        requireEditable(before, username);
        String type = normalizeType(input.workflowType());
        if (!type.equals(before.workflowType())) throw new IllegalArgumentException("Workflow type cannot be changed");
        validateInput(type, input, false);
        List<Long> sources = validateDocuments(input, type, username, id);
        validateDestination(type, input.destinationVaultId(), false);
        int updated = jdbcTemplate.update("""
                UPDATE dms.vault_workflow_mst
                   SET workflow_description = ?, source_vault_id = ?, destination_vault_id = ?,
                       total_documents = ?, remarks = ?, source_organization_code = ?,
                       destination_organization_code = ?, workflow_status = 'D',
                       submitted_by = NULL, submitted_datetime = NULL, rejected_by = NULL,
                       rejected_datetime = NULL, rejection_remarks = NULL, updated_by = ?,
                       updated_datetime = CURRENT_TIMESTAMP
                 WHERE workflow_id = ? AND workflow_status IN ('D', 'R')
                """, clean(input.workflowDescription()), commonSource(sources), input.destinationVaultId(),
                input.documents().size(), clean(input.remarks()), commonSourceOrganization(input),
                clean(input.destinationOrganizationCode()), username, id);
        requireOne(updated, "Vault workflow draft could not be updated");
        jdbcTemplate.update("DELETE FROM dms.vault_document_wb WHERE workflow_id = ?", id);
        insertItems(id, input, type, "D", username);
        auditInput(id, before.workflowCode(), type, input.documents(), username, "U",
                "Updated vault workflow draft", clean(input.remarks()), ipAddress);
        return find(id);
    }

    @Transactional
    public VaultWorkflowRecord submit(long id, String username, String ipAddress) {
        VaultWorkflowRecord workflow = findForUpdate(id);
        requireEditable(workflow, username);
        validateExistingItems(workflow, username);
        int changed = jdbcTemplate.update("""
                UPDATE dms.vault_workflow_mst
                   SET workflow_status = 'P', submitted_by = ?, submitted_datetime = CURRENT_TIMESTAMP,
                       rejected_by = NULL, rejected_datetime = NULL, rejection_remarks = NULL,
                       updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                 WHERE workflow_id = ? AND workflow_status IN ('D', 'R')
                """, username, username, id);
        requireOne(changed, "Vault workflow could not be submitted");
        jdbcTemplate.update("""
                UPDATE dms.vault_document_wb
                   SET workflow_status = 'P', updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                       rejected_by = NULL, rejected_datetime = NULL, rejection_remarks = NULL
                 WHERE workflow_id = ?
                """, username, id);
        auditItems(id, workflow.workflowCode(), workflow.workflowType(), workflow.documents(), username, "P",
                "Submitted vault workflow", "Vault workflow submitted for approval.", ipAddress);
        return find(id);
    }

    @Transactional
    public VaultWorkflowRecord approve(long id, String username, String ipAddress) {
        VaultWorkflowRecord workflow = findForUpdate(id);
        if (!"P".equals(workflow.workflowStatus())) {
            throw new IllegalStateException("Only a pending vault workflow can be approved");
        }
        if (workflow.submittedBy() == null || workflow.submittedBy().equalsIgnoreCase(username)) {
            throw new IllegalStateException("The submitter cannot approve their own vault workflow");
        }
        validateExistingItems(workflow, username);
        for (VaultWorkflowItem item : workflow.documents()) {
            archiveCurrent(item.imageId(), username);
            applyApprovedItem(workflow, item, username);
        }
        jdbcTemplate.update("""
                UPDATE dms.vault_workflow_mst
                   SET workflow_status = 'A', approved_by = ?, approved_datetime = CURRENT_TIMESTAMP,
                       updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                 WHERE workflow_id = ? AND workflow_status = 'P'
                """, username, username, id);
        jdbcTemplate.update("""
                UPDATE dms.vault_document_wb
                   SET workflow_status = 'A', approved_by = ?, approved_datetime = CURRENT_TIMESTAMP,
                       updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                 WHERE workflow_id = ? AND workflow_status = 'P'
                """, username, username, id);
        auditItems(id, workflow.workflowCode(), workflow.workflowType(), workflow.documents(), username, "A",
                "Approved vault workflow", "Vault workflow approved.", ipAddress);
        return find(id);
    }

    @Transactional
    public VaultWorkflowRecord reject(long id, String reason, String username, String ipAddress) {
        VaultWorkflowRecord workflow = findForUpdate(id);
        if (!"P".equals(workflow.workflowStatus())) {
            throw new IllegalStateException("Only a pending vault workflow can be rejected");
        }
        if (workflow.submittedBy() == null || workflow.submittedBy().equalsIgnoreCase(username)) {
            throw new IllegalStateException("The submitter cannot reject their own vault workflow");
        }
        int changed = jdbcTemplate.update("""
                UPDATE dms.vault_workflow_mst
                   SET workflow_status = 'R', rejected_by = ?, rejected_datetime = CURRENT_TIMESTAMP,
                       rejection_remarks = ?, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                 WHERE workflow_id = ? AND workflow_status = 'P'
                """, username, reason.trim(), username, id);
        requireOne(changed, "Vault workflow could not be rejected");
        jdbcTemplate.update("""
                UPDATE dms.vault_document_wb
                   SET workflow_status = 'R', rejected_by = ?, rejected_datetime = CURRENT_TIMESTAMP,
                       rejection_remarks = ?, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                 WHERE workflow_id = ?
                """, username, reason.trim(), username, id);
        auditItems(id, workflow.workflowCode(), workflow.workflowType(), workflow.documents(), username, "R",
                "Rejected vault workflow", reason.trim(), ipAddress);
        return find(id);
    }

    @Transactional
    public VaultWorkflowRecord cancel(long id, String reason, String username, String ipAddress) {
        VaultWorkflowRecord workflow = findForUpdate(id);
        if (!workflow.requestedBy().equalsIgnoreCase(username)) {
            throw new IllegalStateException("Only the requester can cancel this vault workflow");
        }
        if (!Set.of("D", "P", "R").contains(workflow.workflowStatus())) {
            throw new IllegalStateException("Only draft, pending, or rejected workflows can be cancelled");
        }
        int changed = jdbcTemplate.update("""
                UPDATE dms.vault_workflow_mst
                   SET workflow_status = 'X', cancelled_by = ?, cancelled_datetime = CURRENT_TIMESTAMP,
                       cancellation_remarks = ?, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                 WHERE workflow_id = ? AND workflow_status IN ('D', 'P', 'R')
                """, username, clean(reason), username, id);
        requireOne(changed, "Vault workflow could not be cancelled");
        jdbcTemplate.update("""
                UPDATE dms.vault_document_wb
                   SET workflow_status = 'X', updated_by = ?, updated_datetime = CURRENT_TIMESTAMP
                 WHERE workflow_id = ?
                """, username, id);
        auditItems(id, workflow.workflowCode(), workflow.workflowType(), workflow.documents(), username, "X",
                "Cancelled vault workflow", clean(reason), ipAddress);
        return find(id);
    }

    private List<Long> validateDocuments(
            VaultWorkflowInput input, String type, String username, Long ignoredWorkflowId) {
        List<Long> sources = new ArrayList<>();
        Set<Long> uniqueIds = new java.util.HashSet<>();
        for (VaultWorkflowDocumentInput item : input.documents()) {
            if (item.imageId() < 1 || item.imageVersion() < 1 || !uniqueIds.add(item.imageId())) {
                throw new IllegalArgumentException("Workflow documents must have unique positive image IDs and versions");
            }
            Boolean eligible = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1
                          FROM dms.document_master dm
                          JOIN dms.document_type_master dt ON dt.document_type_code = dm.document_type
                          JOIN dms.dms_user du ON LOWER(du.username) = LOWER(?)
                         WHERE dm.image_id = ? AND dm.version = ? AND dm.approval_status = 'A'
                           AND dt.physical_storage_required = TRUE
                           AND dm.version = (
                               SELECT MAX(latest.version) FROM dms.document_master latest
                                WHERE latest.image_id = dm.image_id
                           )
                           AND EXISTS (
                               SELECT 1 FROM dms.user_document_collection udc
                               JOIN dms.doc_type_collection_mapping dtcm ON dtcm.collection_id = udc.collection_id
                                WHERE udc.user_id = du.user_id AND dtcm.document_type = dt.document_type_code
                                  AND dtcm.is_active = TRUE
                           )
                           AND EXISTS (
                               SELECT 1 FROM dms.user_entity_visibility uev
                                WHERE uev.entity_code = dm.reference_code AND uev.user_code = du.username
                           )
                    )
                    """, Boolean.class, username, item.imageId(), item.imageVersion());
            if (!Boolean.TRUE.equals(eligible)) {
                throw new IllegalArgumentException("A selected document is not an accessible, approved latest physical-storage document");
            }
            String currentStatus = jdbcTemplate.query("""
                    SELECT doc_vault_status FROM dms.vault_document_mst WHERE image_id = ? FOR UPDATE
                    """, rs -> rs.next() ? rs.getString(1) : null, item.imageId());
            Long currentVault = jdbcTemplate.query("""
                    SELECT vault_id FROM dms.vault_document_mst WHERE image_id = ?
                    """, rs -> rs.next() ? (Long) rs.getObject(1) : null, item.imageId());
            if (("RTV".equals(type) && currentStatus != null)
                    || ("RFV".equals(type) && !"IN_VAULT".equals(currentStatus))
                    || ("RTVR".equals(type) && !"RETRIEVED".equals(currentStatus))
                    || ("TFV".equals(type) && !"IN_VAULT".equals(currentStatus))
                    || (("ITRFV".equals(type) || "ETRFV".equals(type)) && !"IN_VAULT".equals(currentStatus))) {
                throw new IllegalArgumentException("A selected document's current vault status does not allow this workflow");
            }
            if (item.sourceVaultId() != null && !item.sourceVaultId().equals(currentVault)) {
                throw new IllegalArgumentException("A selected document's source vault no longer matches its current location");
            }
            if (currentVault != null) sources.add(currentVault);
            Boolean activeRequest = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1 FROM dms.vault_document_wb
                         WHERE image_id = ? AND workflow_status IN ('D', 'P')
                           AND workflow_id <> ?
                    )
                    """, Boolean.class, item.imageId(), ignoredWorkflowId == null ? -1L : ignoredWorkflowId);
            if (Boolean.TRUE.equals(activeRequest)) {
                throw new IllegalArgumentException("A selected document already has an open vault workflow");
            }
        }
        return sources;
    }

    private void validateExistingItems(VaultWorkflowRecord workflow, String username) {
        VaultWorkflowInput snapshot = new VaultWorkflowInput(
                workflow.workflowType(), workflow.workflowDescription(), workflow.destinationVaultId(),
                workflow.destinationOrganizationCode(), workflow.remarks(),
                workflow.documents().stream().map(VaultWorkflowRepository::toInput).toList());
        validateInput(workflow.workflowType(), snapshot, true);
        for (VaultWorkflowItem item : workflow.documents()) {
            Boolean valid = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1 FROM dms.document_master dm
                        JOIN dms.document_type_master dt ON dt.document_type_code = dm.document_type
                        WHERE dm.image_id = ? AND dm.version = ? AND dm.approval_status = 'A'
                          AND dt.physical_storage_required = TRUE
                          AND dm.version = (SELECT MAX(latest.version) FROM dms.document_master latest
                                             WHERE latest.image_id = dm.image_id)
                    )
                    """, Boolean.class, item.imageId(), item.imageVersion());
            if (!Boolean.TRUE.equals(valid)) {
                throw new IllegalStateException("A workflow document changed or is no longer eligible");
            }
            String currentStatus = jdbcTemplate.query("""
                    SELECT doc_vault_status FROM dms.vault_document_mst WHERE image_id = ? FOR UPDATE
                    """, rs -> rs.next() ? rs.getString(1) : null, item.imageId());
            String expectedStatus = switch (workflow.workflowType()) {
                case "RTV" -> null;
                case "RFV", "TFV", "ITRFV", "ETRFV" -> "IN_VAULT";
                case "RTVR" -> "RETRIEVED";
                default -> throw new IllegalArgumentException("Unsupported vault workflow type");
            };
            if (!java.util.Objects.equals(currentStatus, expectedStatus)) {
                throw new IllegalStateException("A workflow document's vault status changed before approval");
            }
            Long currentVault = currentVaultId(item.imageId());
            if (item.sourceVaultId() != null && !item.sourceVaultId().equals(currentVault)) {
                throw new IllegalStateException("A workflow document's source tray changed before approval");
            }
            Boolean visible = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1 FROM dms.document_master dm
                        JOIN dms.dms_user du ON LOWER(du.username) = LOWER(?)
                        WHERE dm.image_id = ? AND EXISTS (
                            SELECT 1 FROM dms.user_document_collection udc
                            JOIN dms.doc_type_collection_mapping dtcm ON dtcm.collection_id = udc.collection_id
                            JOIN dms.document_type_master dt ON dt.document_type_code = dm.document_type
                            WHERE udc.user_id = du.user_id AND dtcm.document_type = dt.document_type_code
                              AND dtcm.is_active = TRUE
                        ) AND EXISTS (
                            SELECT 1 FROM dms.user_entity_visibility uev
                            WHERE uev.entity_code = dm.reference_code AND uev.user_code = du.username
                        )
                    )
                    """, Boolean.class, username, item.imageId());
            if (!Boolean.TRUE.equals(visible)) {
                throw new IllegalStateException("You no longer have access to a workflow document");
            }
        }
        validateDestination(workflow.workflowType(), workflow.destinationVaultId(), true);
    }

    private void validateDestination(String type, Long destination, boolean required) {
        boolean needsTray = Set.of("RTV", "ITRFV").contains(type);
        if (required && needsTray && destination == null) {
            throw new IllegalArgumentException("An active destination vault tray is required");
        }
        if (destination != null) {
            Boolean active = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM dms.vault_storage_mst
                                    WHERE vault_id = ? AND is_active = TRUE AND status = 'A')
                    """, Boolean.class, destination);
            if (!Boolean.TRUE.equals(active)) throw new IllegalArgumentException("The selected destination tray is not active");
        }
    }

    private static void validateInput(String type, VaultWorkflowInput input, boolean requireComplete) {
        if (!TYPES.contains(type)) throw new IllegalArgumentException("Unsupported vault workflow type");
        if (input.documents() == null || input.documents().isEmpty()) {
            throw new IllegalArgumentException("At least one document is required");
        }
        if (!requireComplete) return;
        for (VaultWorkflowDocumentInput item : input.documents()) {
            switch (type) {
                case "RTV" -> {
                    if (item.vaultDate() == null || blank(item.vaultRecordedBy())) {
                        throw new IllegalArgumentException("Vault date and Vault By are required");
                    }
                }
                case "RFV" -> {
                    if (item.retrievalDatetime() == null || item.expectedReturnDatetime() == null
                            || blank(item.retrievedBy()) || blank(item.retrievalPurpose())) {
                        throw new IllegalArgumentException(
                                "Retrieval time, expected return, Retrieved By, and purpose are required");
                    }
                    if (item.expectedReturnDatetime().isBefore(item.retrievalDatetime())) {
                        throw new IllegalArgumentException("Expected return must not be before retrieval");
                    }
                }
                case "RTVR" -> {
                    if (item.returnDatetime() == null || blank(item.returnedBy())
                            || blank(item.returnCondition()) || blank(item.returnRemarks())) {
                        throw new IllegalArgumentException("Return time, Returned By, condition, and remarks are required");
                    }
                }
                case "TFV" -> {
                    if (item.terminationDatetime() == null || blank(item.terminationReason())
                            || blank(item.terminationMethod())) {
                        throw new IllegalArgumentException("Termination time, reason, and method are required");
                    }
                }
                case "ITRFV", "ETRFV" -> {
                    if (item.transferDatetime() == null || blank(item.transferReference())
                            || blank(item.receivingOfficer())) {
                        throw new IllegalArgumentException("Transfer time, reference, and receiving officer are required");
                    }
                    if ("ETRFV".equals(type) && blank(input.destinationOrganizationCode())) {
                        throw new IllegalArgumentException("Destination organization is required for external transfer");
                    }
                }
                default -> throw new IllegalArgumentException("Unsupported vault workflow type");
            }
        }
    }

    private void insertItems(long id, VaultWorkflowInput input, String type, String status, String username) {
        for (VaultWorkflowDocumentInput item : input.documents()) {
            jdbcTemplate.update("""
                    INSERT INTO dms.vault_document_wb (
                        workflow_id, image_id, image_version, workflow_type, action_type,
                        source_vault_id, vault_date, vault_recorded_by, destination_vault_id,
                        document_status, retrieval_datetime, expected_return_datetime, retrieved_by,
                        retrieval_purpose, return_datetime, returned_by, return_condition, return_remarks,
                        termination_datetime, termination_reason, termination_method,
                        source_organization_code, destination_organization_code, transfer_datetime,
                        transfer_reference, receiving_officer, received_datetime, transfer_remarks,
                        remarks, workflow_status, created_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                              ?, ?, ?, ?, ?, ?, ?)
                    """, id, item.imageId(), item.imageVersion(), type, "RTV".equals(type) ? "I" : "U",
                    "RTV".equals(type) ? null : currentVaultId(item.imageId()), item.vaultDate(), clean(item.vaultRecordedBy()),
                    input.destinationVaultId(), resultStatus(type), item.retrievalDatetime(),
                    item.expectedReturnDatetime(), clean(item.retrievedBy()),
                    clean(item.retrievalPurpose()), item.returnDatetime(), clean(item.returnedBy()),
                    clean(item.returnCondition()), clean(item.returnRemarks()), item.terminationDatetime(),
                    clean(item.terminationReason()), clean(item.terminationMethod()),
                    clean(item.sourceOrganizationCode()), clean(input.destinationOrganizationCode()),
                    item.transferDatetime(), clean(item.transferReference()), clean(item.receivingOfficer()),
                    item.receivedDatetime(), clean(item.transferRemarks()), clean(item.remarks()), status, username);
        }
    }

    private void archiveCurrent(long imageId, String archiver) {
        int affected = jdbcTemplate.update("""
                INSERT INTO dms.vault_document_au (
                    image_id, image_version, vault_id, doc_vault_status, vault_date,
                    vault_record_datetime, vault_recorded_by, retrieval_datetime,
                    expected_return_datetime, retrieved_by, retrieval_purpose, return_datetime,
                    returned_by, return_condition, termination_datetime, termination_reason,
                    termination_method, source_organization_code, destination_organization_code,
                    transfer_datetime, transfer_reference, receiving_officer, received_datetime,
                    last_workflow_id, is_active, created_by, created_datetime, updated_by,
                    updated_datetime, approved_by, approved_datetime, archived_by, vault_rec_version
                )
                SELECT image_id, image_version, vault_id, doc_vault_status, vault_date,
                       vault_record_datetime, vault_recorded_by, retrieval_datetime,
                       expected_return_datetime, retrieved_by, retrieval_purpose, return_datetime,
                       returned_by, return_condition, termination_datetime, termination_reason,
                       termination_method, source_organization_code, destination_organization_code,
                       transfer_datetime, transfer_reference, receiving_officer, received_datetime,
                       last_workflow_id, is_active, created_by, created_datetime, updated_by,
                       updated_datetime, approved_by, approved_datetime, ?, vault_rec_version
                  FROM dms.vault_document_mst WHERE image_id = ?
                """, archiver, imageId);
        if (affected > 1) throw new IllegalStateException("Vault document history was not archived consistently");
    }

    private void applyApprovedItem(VaultWorkflowRecord workflow, VaultWorkflowItem item, String username) {
        String type = workflow.workflowType();
        if ("RTV".equals(type)) {
            int inserted = jdbcTemplate.update("""
                    INSERT INTO dms.vault_document_mst (
                        image_id, image_version, vault_id, doc_vault_status, vault_date,
                        vault_record_datetime, vault_recorded_by, last_workflow_id, version,
                        is_active, created_by, approved_by, approved_datetime, vault_rec_version
                    ) VALUES (?, ?, ?, 'IN_VAULT', ?, CURRENT_TIMESTAMP, ?, ?, 1,
                              TRUE, ?, ?, CURRENT_TIMESTAMP, 1)
                    """, item.imageId(), item.imageVersion(), workflow.destinationVaultId(),
                    item.vaultDate(), clean(item.vaultRecordedBy()), workflow.workflowId(),
                    workflow.requestedBy(), username);
            requireOne(inserted, "Vault document was not recorded");
            return;
        }
        int updated;
        switch (type) {
            case "RFV" -> updated = jdbcTemplate.update("""
                    UPDATE dms.vault_document_mst
                       SET doc_vault_status = 'RETRIEVED', retrieval_datetime = ?, expected_return_datetime = ?,
                           retrieved_by = ?, retrieval_purpose = ?, last_workflow_id = ?, version = version + 1,
                           vault_rec_version = vault_rec_version + 1, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                           approved_by = ?, approved_datetime = CURRENT_TIMESTAMP
                     WHERE image_id = ? AND doc_vault_status = 'IN_VAULT'
                    """, item.retrievalDatetime(), item.expectedReturnDatetime(), clean(item.retrievedBy()),
                    clean(item.retrievalPurpose()), workflow.workflowId(), workflow.requestedBy(), username, item.imageId());
            case "RTVR" -> updated = jdbcTemplate.update("""
                    UPDATE dms.vault_document_mst
                       SET doc_vault_status = 'IN_VAULT', return_datetime = ?, returned_by = ?,
                           return_condition = ?, last_workflow_id = ?, version = version + 1,
                           vault_rec_version = vault_rec_version + 1, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                           approved_by = ?, approved_datetime = CURRENT_TIMESTAMP
                     WHERE image_id = ? AND doc_vault_status = 'RETRIEVED'
                    """, item.returnDatetime(), clean(item.returnedBy()), clean(item.returnCondition()),
                    workflow.workflowId(), workflow.requestedBy(), username, item.imageId());
            case "TFV" -> updated = jdbcTemplate.update("""
                    UPDATE dms.vault_document_mst
                       SET doc_vault_status = 'TERMINATED', termination_datetime = ?, termination_reason = ?,
                           termination_method = ?, last_workflow_id = ?, version = version + 1,
                           vault_rec_version = vault_rec_version + 1, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                           approved_by = ?, approved_datetime = CURRENT_TIMESTAMP
                     WHERE image_id = ? AND doc_vault_status = 'IN_VAULT'
                    """, item.terminationDatetime(), clean(item.terminationReason()), clean(item.terminationMethod()),
                    workflow.workflowId(), workflow.requestedBy(), username, item.imageId());
            case "ITRFV" -> updated = jdbcTemplate.update("""
                    UPDATE dms.vault_document_mst
                       SET doc_vault_status = 'IN_VAULT', vault_id = ?, source_organization_code = ?,
                           destination_organization_code = ?, transfer_datetime = ?, transfer_reference = ?,
                           receiving_officer = ?, received_datetime = ?, last_workflow_id = ?, version = version + 1,
                           vault_rec_version = vault_rec_version + 1, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                           approved_by = ?, approved_datetime = CURRENT_TIMESTAMP
                     WHERE image_id = ? AND doc_vault_status = 'IN_VAULT'
                    """, workflow.destinationVaultId(), clean(item.sourceOrganizationCode()),
                    clean(workflow.destinationOrganizationCode()), item.transferDatetime(),
                    clean(item.transferReference()), clean(item.receivingOfficer()), item.receivedDatetime(),
                    workflow.workflowId(), workflow.requestedBy(), username, item.imageId());
            case "ETRFV" -> updated = jdbcTemplate.update("""
                    UPDATE dms.vault_document_mst
                       SET doc_vault_status = 'EX_TRANSFER', vault_id = NULL,
                           source_organization_code = ?, destination_organization_code = ?,
                           transfer_datetime = ?, transfer_reference = ?, receiving_officer = ?,
                           received_datetime = ?, last_workflow_id = ?, version = version + 1,
                           vault_rec_version = vault_rec_version + 1, updated_by = ?, updated_datetime = CURRENT_TIMESTAMP,
                           approved_by = ?, approved_datetime = CURRENT_TIMESTAMP
                     WHERE image_id = ? AND doc_vault_status = 'IN_VAULT'
                    """, clean(item.sourceOrganizationCode()), clean(workflow.destinationOrganizationCode()),
                    item.transferDatetime(), clean(item.transferReference()), clean(item.receivingOfficer()),
                    item.receivedDatetime(), workflow.workflowId(), workflow.requestedBy(), username, item.imageId());
            default -> throw new IllegalArgumentException("Unsupported vault workflow type");
        }
        requireOne(updated, "Vault document state changed before approval");
    }

    private void auditInput(
            long id, String code, String type, List<VaultWorkflowDocumentInput> items,
            String username, String action, String description, String remarks, String ipAddress) {
        insertAudit(action, WORKFLOW_AUDIT_TYPE, code, username, description, remarks, ipAddress);
        for (VaultWorkflowDocumentInput item : items) {
            insertAudit(action, DOCUMENT_AUDIT_TYPE, Long.toString(item.imageId()), username,
                    description + " (" + type + ", " + code + ")", remarks, ipAddress);
        }
    }

    private void auditItems(
            long id, String code, String type, List<VaultWorkflowItem> items,
            String username, String action, String description, String remarks, String ipAddress) {
        insertAudit(action, WORKFLOW_AUDIT_TYPE, code, username, description, remarks, ipAddress);
        for (VaultWorkflowItem item : items) {
            insertAudit(action, DOCUMENT_AUDIT_TYPE, Long.toString(item.imageId()), username,
                    description + " (" + type + ", " + code + ")", remarks, ipAddress);
        }
    }

    private void insertAudit(
            String action, String auditType, String code, String username,
            String description, String remarks, String ipAddress) {
        jdbcTemplate.update("""
                INSERT INTO dms.app_audit (
                    action_type, wflow_type, wflow_code, action_by,
                    action_description, remarks, ip_address
                ) VALUES (?, ?, ?, ?, ?, ?, ?::inet)
                """, action, auditType, code, username, description, remarks, ipAddress);
    }

    private VaultWorkflowRecord withItems(VaultWorkflowRecord workflow) {
        List<VaultWorkflowItem> items = jdbcTemplate.query(
                "SELECT " + ITEM_COLUMNS + " FROM dms.vault_document_wb WHERE workflow_id = ? ORDER BY vault_document_wb_id",
                this::mapItem, workflow.workflowId());
        return new VaultWorkflowRecord(
                workflow.workflowId(), workflow.workflowCode(), workflow.workflowType(),
                workflow.workflowDescription(), workflow.sourceVaultId(), workflow.destinationVaultId(),
                workflow.workflowStatus(), workflow.totalDocuments(), workflow.requestedBy(),
                workflow.requestedDatetime(), workflow.submittedBy(), workflow.submittedDatetime(),
                workflow.approvedBy(), workflow.approvedDatetime(), workflow.rejectedBy(),
                workflow.rejectedDatetime(), workflow.rejectionRemarks(), workflow.cancelledBy(),
                workflow.cancelledDatetime(), workflow.cancellationRemarks(), workflow.remarks(),
                workflow.sourceOrganizationCode(), workflow.destinationOrganizationCode(), workflow.createdBy(),
                workflow.createdDatetime(), workflow.updatedBy(), workflow.updatedDatetime(), items);
    }

    private VaultWorkflowRecord findForUpdate(long id) {
        List<VaultWorkflowRecord> rows = jdbcTemplate.query(
                "SELECT " + WORKFLOW_COLUMNS + " FROM dms.vault_workflow_mst WHERE workflow_id = ? FOR UPDATE",
                this::mapWorkflow, id);
        if (rows.isEmpty()) throw new NoSuchElementException("Vault workflow not found");
        return withItems(rows.getFirst());
    }

    private VaultWorkflowRecord mapWorkflow(ResultSet rs, int rowNum) throws SQLException {
        return new VaultWorkflowRecord(
                rs.getLong("workflow_id"), rs.getString("workflow_code"), rs.getString("workflow_type"),
                rs.getString("workflow_description"), (Long) rs.getObject("source_vault_id"),
                (Long) rs.getObject("destination_vault_id"), rs.getString("workflow_status"),
                rs.getInt("total_documents"), rs.getString("requested_by"),
                rs.getObject("requested_datetime", OffsetDateTime.class), rs.getString("submitted_by"),
                rs.getObject("submitted_datetime", OffsetDateTime.class), rs.getString("approved_by"),
                rs.getObject("approved_datetime", OffsetDateTime.class), rs.getString("rejected_by"),
                rs.getObject("rejected_datetime", OffsetDateTime.class), rs.getString("rejection_remarks"),
                rs.getString("cancelled_by"), rs.getObject("cancelled_datetime", OffsetDateTime.class),
                rs.getString("cancellation_remarks"), rs.getString("remarks"),
                rs.getString("source_organization_code"), rs.getString("destination_organization_code"),
                rs.getString("created_by"), rs.getObject("created_datetime", OffsetDateTime.class),
                rs.getString("updated_by"), rs.getObject("updated_datetime", OffsetDateTime.class), List.of());
    }

    private VaultWorkflowItem mapItem(ResultSet rs, int rowNum) throws SQLException {
        return new VaultWorkflowItem(
                rs.getLong("vault_document_wb_id"), rs.getLong("image_id"), rs.getInt("image_version"),
                rs.getString("workflow_type"), rs.getString("action_type"),
                (Long) rs.getObject("source_vault_id"), rs.getObject("vault_date", java.time.LocalDate.class),
                rs.getString("vault_recorded_by"), (Long) rs.getObject("destination_vault_id"),
                rs.getString("document_status"), rs.getObject("retrieval_datetime", OffsetDateTime.class),
                rs.getObject("expected_return_datetime", OffsetDateTime.class), rs.getString("retrieved_by"),
                rs.getString("retrieval_purpose"), rs.getObject("return_datetime", OffsetDateTime.class),
                rs.getString("returned_by"), rs.getString("return_condition"), rs.getString("return_remarks"),
                rs.getObject("termination_datetime", OffsetDateTime.class), rs.getString("termination_reason"),
                rs.getString("termination_method"), rs.getString("source_organization_code"),
                rs.getString("destination_organization_code"), rs.getObject("transfer_datetime", OffsetDateTime.class),
                rs.getString("transfer_reference"), rs.getString("receiving_officer"),
                rs.getObject("received_datetime", OffsetDateTime.class), rs.getString("transfer_remarks"),
                rs.getString("remarks"), rs.getString("workflow_status"), rs.getString("created_by"),
                rs.getObject("created_datetime", OffsetDateTime.class), rs.getString("approved_by"),
                rs.getObject("approved_datetime", OffsetDateTime.class), rs.getString("rejected_by"),
                rs.getObject("rejected_datetime", OffsetDateTime.class), rs.getString("rejection_remarks"));
    }

    private static VaultWorkflowDocumentInput toInput(VaultWorkflowItem item) {
        return new VaultWorkflowDocumentInput(
                item.imageId(), item.imageVersion(), item.sourceVaultId(), item.vaultDate(),
                item.vaultRecordedBy(), item.retrievalDatetime(), item.expectedReturnDatetime(),
                item.retrievedBy(), item.retrievalPurpose(), item.returnDatetime(), item.returnedBy(),
                item.returnCondition(), item.returnRemarks(), item.terminationDatetime(),
                item.terminationReason(), item.terminationMethod(), item.sourceOrganizationCode(), item.transferDatetime(),
                item.transferReference(), item.receivingOfficer(), item.receivedDatetime(),
                item.transferRemarks(), item.remarks());
    }

    private Long currentVaultId(long imageId) {
        return jdbcTemplate.query("""
                SELECT vault_id FROM dms.vault_document_mst WHERE image_id = ?
                """, rs -> rs.next() ? rs.getObject(1, Long.class) : null, imageId);
    }

    private static String resultStatus(String type) {
        return switch (type) {
            case "RTV", "RTVR", "ITRFV" -> "IN_VAULT";
            case "RFV" -> "RETRIEVED";
            case "TFV" -> "TERMINATED";
            case "ETRFV" -> "EX_TRANSFER";
            default -> throw new IllegalArgumentException("Unsupported vault workflow type");
        };
    }

    private static String normalizeType(String type) {
        String normalized = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(normalized)) throw new IllegalArgumentException("Unsupported vault workflow type");
        return normalized;
    }

    private static Long commonSource(List<Long> sources) {
        return sources.isEmpty() || sources.stream().distinct().count() > 1 ? null : sources.getFirst();
    }

    private static String commonSourceOrganization(VaultWorkflowInput input) {
        List<String> values = input.documents().stream().map(VaultWorkflowDocumentInput::sourceOrganizationCode)
                .filter(value -> value != null && !value.isBlank()).distinct().toList();
        return values.size() == 1 ? values.getFirst() : null;
    }

    private static void requireEditable(VaultWorkflowRecord workflow, String username) {
        if (!workflow.requestedBy().equalsIgnoreCase(username)) {
            throw new IllegalStateException("Only the requester can edit or submit this vault workflow");
        }
        if (!Set.of("D", "R").contains(workflow.workflowStatus())) {
            throw new IllegalStateException("Only draft or rejected vault workflows can be edited");
        }
    }

    private static void addLike(StringBuilder where, List<Object> params, String column, String value) {
        if (value != null && !value.isBlank()) {
            where.append(" AND LOWER(").append(column).append(") LIKE LOWER(?)");
            params.add("%" + value.trim() + "%");
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static void requireOne(int affected, String message) {
        if (affected != 1) throw new IllegalStateException(message);
    }

    private static void requireOneRow(int affected, String message) {
        if (affected != 1) throw new IllegalStateException(message);
    }
}
