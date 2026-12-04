package com.abgl.dms.documentaudit;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.audit.AppAuditService;
import com.abgl.dms.documentupload.DocumentNotAccessibleException;
import com.abgl.dms.repository.DocumentAuditRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DocumentAuditService {

    private final DocumentAuditRepository documentAuditRepository;
    private final AppAuditService appAuditService;

    public DocumentAuditService(
            DocumentAuditRepository documentAuditRepository, AppAuditService appAuditService) {
        this.documentAuditRepository = documentAuditRepository;
        this.appAuditService = appAuditService;
    }

    public List<AppAuditItem> getAudit(long imageId, String workflowType, String username) {
        if (imageId < 1) {
            throw new IllegalArgumentException("Image ID must be positive");
        }
        if (workflowType == null || workflowType.isBlank()) {
            throw new IllegalArgumentException("workflowType is required");
        }
        if (!documentAuditRepository.isVisibleToUser(imageId, username)) {
            throw new DocumentNotAccessibleException();
        }
        return appAuditService.getAudit(workflowType, Long.toString(imageId));
    }
}
