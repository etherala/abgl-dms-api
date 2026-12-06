package com.abgl.dms.documenttype;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DocumentTypeMaintenanceInput(
        @NotBlank @Size(max = 30) String documentTypeCode,
        @NotBlank @Size(max = 100) String documentCategory,
        @NotBlank @Size(max = 150) String documentTypeName,
        String description,
        @Min(0) Integer retentionPeriodValue,
        @Size(max = 20) String retentionPeriodUnit,
        @Size(max = 30) String masterRetentionCode,
        Boolean criticalIndicator,
        @NotBlank @Size(max = 30) String approvalType,
        Boolean expiryTrackingIndicator,
        Boolean expiryDateMandatory,
        @Min(0) Integer advanceWarningDays,
        @Min(0) Integer escalationDays,
        Boolean physicalStorageRequired,
        @Size(max = 50) String defaultStorageType,
        Boolean isActive,
        @NotNull List<@NotBlank @Size(max = 30) String> collectionIds
) {}
