package com.abgl.dms.vaultworkflow;

import java.time.OffsetDateTime;
import java.util.List;

public record VaultWorkflowRecord(
        long workflowId,
        String workflowCode,
        String workflowType,
        String workflowDescription,
        Long sourceVaultId,
        Long destinationVaultId,
        String workflowStatus,
        int totalDocuments,
        String requestedBy,
        OffsetDateTime requestedDatetime,
        String submittedBy,
        OffsetDateTime submittedDatetime,
        String approvedBy,
        OffsetDateTime approvedDatetime,
        String rejectedBy,
        OffsetDateTime rejectedDatetime,
        String rejectionRemarks,
        String cancelledBy,
        OffsetDateTime cancelledDatetime,
        String cancellationRemarks,
        String remarks,
        String sourceOrganizationCode,
        String destinationOrganizationCode,
        String createdBy,
        OffsetDateTime createdDatetime,
        String updatedBy,
        OffsetDateTime updatedDatetime,
        List<VaultWorkflowItem> documents
) {}
