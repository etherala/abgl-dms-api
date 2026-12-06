package com.abgl.dms.reports;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record ReportLovRequest(@NotNull Map<String, Object> parameters) {}
