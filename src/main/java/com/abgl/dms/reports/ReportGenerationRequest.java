package com.abgl.dms.reports;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.Map;

public record ReportGenerationRequest(
        @NotBlank @Pattern(regexp = "(?i)PDF|XLSX") String format,
        @NotNull Map<String, Object> parameters
) {}
