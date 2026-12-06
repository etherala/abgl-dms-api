package com.abgl.dms.controller;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.vaultworkflow.VaultWorkflowCancellation;
import com.abgl.dms.vaultworkflow.VaultWorkflowInput;
import com.abgl.dms.vaultworkflow.VaultWorkflowPage;
import com.abgl.dms.vaultworkflow.VaultWorkflowRecord;
import com.abgl.dms.vaultworkflow.VaultWorkflowRejection;
import com.abgl.dms.vaultworkflow.VaultWorkflowSearch;
import com.abgl.dms.vaultworkflow.VaultWorkflowService;
import com.abgl.dms.vaultworkflow.VaultDocumentPage;
import com.abgl.dms.vaultworkflow.VaultDocumentSearch;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/vault/workflows")
public class VaultWorkflowController {

    private final VaultWorkflowService service;

    public VaultWorkflowController(VaultWorkflowService service) {
        this.service = service;
    }

    @PostMapping("/search")
    public VaultWorkflowPage search(@Valid @RequestBody VaultWorkflowSearch search) {
        return service.search(search);
    }

    @PostMapping("/documents/search")
    public VaultDocumentPage searchDocuments(
            Authentication authentication, @Valid @RequestBody VaultDocumentSearch search) {
        return service.searchDocuments(authentication.getName(), search);
    }

    @PostMapping
    public VaultWorkflowRecord createDraft(
            Authentication authentication,
            @Valid @RequestBody VaultWorkflowInput input,
            HttpServletRequest request) {
        return service.createDraft(input, authentication.getName(), request.getRemoteAddr());
    }

    @GetMapping("/{id}")
    public VaultWorkflowRecord get(@PathVariable long id) {
        return service.get(id);
    }

    @PutMapping("/{id}/draft")
    public VaultWorkflowRecord updateDraft(
            Authentication authentication,
            @PathVariable long id,
            @Valid @RequestBody VaultWorkflowInput input,
            HttpServletRequest request) {
        return service.updateDraft(id, input, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/{id}/submit")
    public VaultWorkflowRecord submit(
            Authentication authentication, @PathVariable long id, HttpServletRequest request) {
        return service.submit(id, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/{id}/approve")
    public VaultWorkflowRecord approve(
            Authentication authentication, @PathVariable long id, HttpServletRequest request) {
        return service.approve(id, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/{id}/reject")
    public VaultWorkflowRecord reject(
            Authentication authentication,
            @PathVariable long id,
            @Valid @RequestBody VaultWorkflowRejection rejection,
            HttpServletRequest request) {
        return service.reject(id, rejection.reason(), authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/{id}/cancel")
    public VaultWorkflowRecord cancel(
            Authentication authentication,
            @PathVariable long id,
            @RequestBody(required = false) VaultWorkflowCancellation cancellation,
            HttpServletRequest request) {
        return service.cancel(id, cancellation == null ? null : cancellation.remarks(),
                authentication.getName(), request.getRemoteAddr());
    }

    @GetMapping("/{id}/audit")
    public List<AppAuditItem> workflowAudit(@PathVariable long id) {
        return service.getWorkflowAudit(id);
    }

    @GetMapping("/documents/{imageId}/audit")
    public List<AppAuditItem> documentAudit(Authentication authentication, @PathVariable long imageId) {
        return service.getDocumentAudit(imageId, authentication.getName());
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(NoSuchElementException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleConflict(IllegalStateException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", exception.getMessage()));
    }
}
