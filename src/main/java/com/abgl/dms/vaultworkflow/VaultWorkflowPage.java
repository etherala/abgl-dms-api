package com.abgl.dms.vaultworkflow;

import java.util.List;

public record VaultWorkflowPage(
        List<VaultWorkflowRecord> items,
        long total,
        int page,
        int size
) {}
