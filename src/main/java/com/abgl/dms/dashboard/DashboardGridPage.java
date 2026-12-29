package com.abgl.dms.dashboard;

import java.util.List;
import java.util.Map;

public record DashboardGridPage(
        List<Map<String, Object>> rows,
        long totalRows,
        int startRow,
        int endRow) {}
