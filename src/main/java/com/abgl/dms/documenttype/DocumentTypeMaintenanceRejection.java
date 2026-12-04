package com.abgl.dms.documenttype;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DocumentTypeMaintenanceRejection(
        @NotBlank @Size(max = 5000) String reason
) {}
