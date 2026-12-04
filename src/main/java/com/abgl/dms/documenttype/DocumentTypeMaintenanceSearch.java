package com.abgl.dms.documenttype;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record DocumentTypeMaintenanceSearch(
        @Size(max = 30) String documentTypeCode,
        @Size(max = 100) String documentCategory,
        @Size(max = 150) String documentTypeName,
        @Size(max = 1) String status,
        Boolean isActive,
        @Min(0) Integer page,
        @Min(1) @Max(200) Integer size
) {}
