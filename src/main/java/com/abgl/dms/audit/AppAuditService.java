package com.abgl.dms.audit;

import com.abgl.dms.repository.AppAuditRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AppAuditService {

    private final AppAuditRepository repository;

    public AppAuditService(AppAuditRepository repository) {
        this.repository = repository;
    }

    public List<AppAuditItem> getAudit(String workflowType, String workflowCode) {
        if (workflowCode == null || workflowCode.isBlank()) {
            throw new IllegalArgumentException("workflowCode is required");
        }
        return getAudit(workflowType, List.of(workflowCode));
    }

    public List<AppAuditItem> getAudit(String workflowType, List<String> workflowCodes) {
        if (workflowType == null || workflowType.isBlank()) {
            throw new IllegalArgumentException("workflowType is required");
        }
        if (workflowCodes == null || workflowCodes.isEmpty()
                || workflowCodes.stream().anyMatch(code -> code == null || code.isBlank())) {
            throw new IllegalArgumentException("At least one workflowCode is required");
        }
        return repository.findByWorkflowCodes(workflowType, workflowCodes.stream().distinct().toList());
    }

    public List<AppAuditItem> getVaultRecordAudit(String workflowType, String workflowCode) {
        validateWorkflow(workflowType, workflowCode);
        return repository.findVaultRecordAudit(workflowType, workflowCode);
    }

    public List<AppAuditItem> getVaultWorkbenchAudit(String workflowType, String workflowCode) {
        validateWorkflow(workflowType, workflowCode);
        return repository.findVaultWorkbenchAudit(
                workflowType, workflowCode, "Approved workbench request: " + workflowCode);
    }

    private static void validateWorkflow(String workflowType, String workflowCode) {
        if (workflowType == null || workflowType.isBlank()) {
            throw new IllegalArgumentException("workflowType is required");
        }
        if (workflowCode == null || workflowCode.isBlank()) {
            throw new IllegalArgumentException("workflowCode is required");
        }
    }
}
