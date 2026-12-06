package com.abgl.dms.reports;

import java.util.List;

public record ReportSummary(
        String reportCode,
        String reportName,
        String reportDescription,
        boolean allowPdf,
        boolean allowExcel,
        String defaultFormat,
        List<String> supportedFormats
) {}
