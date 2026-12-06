package com.abgl.dms.vaultworkflow;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.audit.AppAuditService;
import com.abgl.dms.repository.VaultDocumentRepository;
import com.abgl.dms.repository.VaultWorkflowRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class VaultWorkflowService {

    private static final Set<String> TYPES = Set.of("RTV", "RFV", "RTVR", "TFV", "ITRFV", "ETRFV");

    private final VaultWorkflowRepository repository;
    private final VaultDocumentRepository documentRepository;
    private final AppAuditService appAuditService;

    public VaultWorkflowService(
            VaultWorkflowRepository repository,
            VaultDocumentRepository documentRepository,
            AppAuditService appAuditService) {
        this.repository = repository;
        this.documentRepository = documentRepository;
        this.appAuditService = appAuditService;
    }

    public VaultDocumentPage searchDocuments(
            String username, VaultDocumentSearch request) {
        int page = request.page() == null ? 0 : request.page();
        int size = request.size() == null ? 25 : request.size();
        if (page < 0 || size < 1 || size > 200) {
            throw new IllegalArgumentException("Page must be non-negative and size must be between 1 and 200");
        }
        String status = clean(request.status());
        if (status != null && !Set.of("IN_VAULT", "RETRIEVED", "IN_TRANSFER", "EX_TRANSFER", "TERMINATED")
                .contains(status.toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Unsupported vault document status");
        }
        return documentRepository.search(username, new VaultDocumentSearch(
                clean(request.keyword()), status, page, size), page, size);
    }

    public VaultWorkflowPage search(VaultWorkflowSearch request) {
        String workflowType = clean(request.workflowType());
        if (workflowType != null && !TYPES.contains(workflowType.toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Unsupported vault workflow type");
        }
        int page = request.page() == null ? 0 : request.page();
        int size = request.size() == null ? 25 : request.size();
        if (page < 0 || size < 1 || size > 200) {
            throw new IllegalArgumentException("Page must be non-negative and size must be between 1 and 200");
        }
        return repository.search(new VaultWorkflowSearch(
                clean(request.workflowCode()), workflowType, request.statuses(),
                clean(request.requestedBy()), page, size));
    }

    public VaultWorkflowRecord get(long id) {
        return repository.find(id);
    }

    public VaultWorkflowRecord createDraft(VaultWorkflowInput input, String username, String ipAddress) {
        return repository.createDraft(input, username, ipAddress);
    }

    public VaultWorkflowRecord updateDraft(long id, VaultWorkflowInput input, String username, String ipAddress) {
        return repository.updateDraft(id, input, username, ipAddress);
    }

    public VaultWorkflowRecord submit(long id, String username, String ipAddress) {
        return repository.submit(id, username, ipAddress);
    }

    public VaultWorkflowRecord approve(long id, String username, String ipAddress) {
        return repository.approve(id, username, ipAddress);
    }

    public VaultWorkflowRecord reject(long id, String reason, String username, String ipAddress) {
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Rejection reason is required");
        return repository.reject(id, reason, username, ipAddress);
    }

    public VaultWorkflowRecord cancel(long id, String reason, String username, String ipAddress) {
        return repository.cancel(id, reason, username, ipAddress);
    }

    public List<AppAuditItem> getWorkflowAudit(long id) {
        VaultWorkflowRecord workflow = repository.find(id);
        return appAuditService.getAudit("VAULT_WORKFLOW", workflow.workflowCode());
    }

    public List<AppAuditItem> getDocumentAudit(long imageId, String username) {
        if (imageId < 1) throw new IllegalArgumentException("Image ID must be positive");
        documentRepository.validateVisibleDocument(username, imageId);
        List<AppAuditItem> audit = new ArrayList<>();
        for (String type : List.of("DOC_UPLOAD", "DOC_EDIT", "DOC_REINDEX", "VAULT_DOCUMENT")) {
            audit.addAll(appAuditService.getAudit(type, Long.toString(imageId)));
        }
        return audit.stream()
                .sorted(Comparator.comparing(AppAuditItem::actionAt).reversed()
                        .thenComparing(AppAuditItem::auditId, Comparator.reverseOrder()))
                .toList();
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
