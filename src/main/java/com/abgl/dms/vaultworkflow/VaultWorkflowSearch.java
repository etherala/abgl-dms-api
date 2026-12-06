package com.abgl.dms.vaultworkflow;

import java.util.List;

public record VaultWorkflowSearch(
        String workflowCode,
        String workflowType,
        List<String> statuses,
        String requestedBy,
        Integer page,
        Integer size
) {}
