package com.abgl.dms.vaultworkflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record VaultWorkflowInput(
        @NotNull String workflowType,
        String workflowDescription,
        Long destinationVaultId,
        String destinationOrganizationCode,
        String remarks,
        @NotEmpty List<@Valid VaultWorkflowDocumentInput> documents
) {}
