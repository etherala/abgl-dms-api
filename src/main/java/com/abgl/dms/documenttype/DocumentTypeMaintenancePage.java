package com.abgl.dms.documenttype;

import java.util.List;

public record DocumentTypeMaintenancePage(
        List<DocumentTypeMaintenanceRecord> items,
        long total,
        int page,
        int size
) {}
