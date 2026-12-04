package com.abgl.dms.audit;

import java.time.OffsetDateTime;

public record AppAuditItem(
        long auditId,
        String actionType,
        String workflowType,
        String workflowCode,
        String actionBy,
        OffsetDateTime actionAt,
        String actionDescription,
        String remarks
) {}
