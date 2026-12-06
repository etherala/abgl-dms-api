package com.abgl.dms.vaultworkflow;

import jakarta.validation.constraints.NotBlank;

public record VaultWorkflowRejection(@NotBlank String reason) {}
