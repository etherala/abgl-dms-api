package com.abgl.dms.vaultworkflow;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record VaultWorkflowDocumentInput(
        long imageId,
        int imageVersion,
        Long sourceVaultId,
        LocalDate vaultDate,
        String vaultRecordedBy,
        OffsetDateTime retrievalDatetime,
        OffsetDateTime expectedReturnDatetime,
        String retrievedBy,
        String retrievalPurpose,
        OffsetDateTime returnDatetime,
        String returnedBy,
        String returnCondition,
        String returnRemarks,
        OffsetDateTime terminationDatetime,
        String terminationReason,
        String terminationMethod,
        String sourceOrganizationCode,
        OffsetDateTime transferDatetime,
        String transferReference,
        String receivingOfficer,
        OffsetDateTime receivedDatetime,
        String transferRemarks,
        String remarks
) {}
