package com.abgl.dms.reports;

import java.util.List;

public record ReportDefinition(
        ReportSummary report,
        List<ReportParameter> parameters
) {}
