package com.abgl.dms.controller;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.documenttype.DocumentType;
import com.abgl.dms.documenttype.DocumentTypeMaintenanceInput;
import com.abgl.dms.documenttype.DocumentTypeMaintenancePage;
import com.abgl.dms.documenttype.DocumentTypeMaintenanceRecord;
import com.abgl.dms.documenttype.DocumentTypeMaintenanceRejection;
import com.abgl.dms.documenttype.DocumentTypeMaintenanceSearch;
import com.abgl.dms.documenttype.DocumentTypeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/document-types")
@Validated
public class DocumentTypeController {

    private final DocumentTypeService documentTypeService;

    public DocumentTypeController(DocumentTypeService documentTypeService) {
        this.documentTypeService = documentTypeService;
    }

    @GetMapping
    public List<DocumentType> getActiveDocumentTypes(
            @RequestParam("categoryCode") @NotBlank @Size(max = 100) String categoryCode) {
        return documentTypeService.getActiveByCategory(categoryCode.trim());
    }

    @PostMapping("/maintenance/search")
    public DocumentTypeMaintenancePage search(
            @Valid @RequestBody DocumentTypeMaintenanceSearch search) {
        return documentTypeService.search(search);
    }

    @GetMapping("/maintenance/records/{id}")
    public DocumentTypeMaintenanceRecord getRecord(@PathVariable long id) {
        return documentTypeService.getRecord(id);
    }

    @GetMapping("/maintenance/records/{id}/approved")
    public DocumentTypeMaintenanceRecord getApprovedRecord(@PathVariable long id) {
        return documentTypeService.getApprovedRecord(id);
    }

    @GetMapping("/maintenance/records/{id}/history")
    public Map<String, List<DocumentTypeMaintenanceRecord>> getHistory(@PathVariable long id) {
        return Map.of("items", documentTypeService.getHistory(id));
    }

    @GetMapping("/maintenance/records/{id}/audit")
    public List<AppAuditItem> getAudit(@PathVariable long id) {
        return documentTypeService.getAudit(id);
    }

    @PostMapping("/maintenance/records/draft")
    public DocumentTypeMaintenanceRecord createDraft(
            Authentication authentication,
            @Valid @RequestBody DocumentTypeMaintenanceInput input,
            HttpServletRequest request) {
        return documentTypeService.createDraft(
                input, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/maintenance/records/{id}/draft")
    public DocumentTypeMaintenanceRecord createEditDraft(
            Authentication authentication,
            @PathVariable long id,
            @Valid @RequestBody DocumentTypeMaintenanceInput input,
            HttpServletRequest request) {
        return documentTypeService.createEditDraft(
                id, input, authentication.getName(), request.getRemoteAddr());
    }

    @GetMapping("/maintenance/workbench/{id}")
    public DocumentTypeMaintenanceRecord getWorkbench(@PathVariable long id) {
        return documentTypeService.getWorkbench(id);
    }

    @GetMapping("/maintenance/workbench/{id}/audit")
    public List<AppAuditItem> getWorkbenchAudit(@PathVariable long id) {
        return documentTypeService.getAudit(id);
    }

    @PutMapping("/maintenance/workbench/{id}/draft")
    public DocumentTypeMaintenanceRecord updateDraft(
            Authentication authentication,
            @PathVariable long id,
            @Valid @RequestBody DocumentTypeMaintenanceInput input,
            HttpServletRequest request) {
        return documentTypeService.updateDraft(
                id, input, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/maintenance/workbench/{id}/submit")
    public DocumentTypeMaintenanceRecord submit(
            Authentication authentication,
            @PathVariable long id,
            HttpServletRequest request) {
        return documentTypeService.submit(id, authentication.getName(), request.getRemoteAddr());
    }

    @PutMapping("/maintenance/records/{id}")
    public DocumentTypeMaintenanceRecord updateApproved(
            Authentication authentication,
            @PathVariable long id,
            @Valid @RequestBody DocumentTypeMaintenanceInput input,
            HttpServletRequest request) {
        return documentTypeService.updateApproved(
                id, input, authentication.getName(), request.getRemoteAddr());
    }

    @GetMapping("/maintenance/pending")
    public Map<String, List<DocumentTypeMaintenanceRecord>> getPending() {
        return Map.of("items", documentTypeService.getPending());
    }

    @PostMapping("/maintenance/workbench/{id}/approve")
    public DocumentTypeMaintenanceRecord approve(
            Authentication authentication,
            @PathVariable long id,
            HttpServletRequest request) {
        return documentTypeService.approve(id, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/maintenance/workbench/{id}/reject")
    public DocumentTypeMaintenanceRecord reject(
            Authentication authentication,
            @PathVariable long id,
            @Valid @RequestBody DocumentTypeMaintenanceRejection rejection,
            HttpServletRequest request) {
        return documentTypeService.reject(
                id, authentication.getName(), rejection.reason(), request.getRemoteAddr());
    }

    @DeleteMapping("/maintenance/workbench/{id}")
    public DocumentTypeMaintenanceRecord deleteDraft(
            Authentication authentication,
            @PathVariable long id,
            HttpServletRequest request) {
        return documentTypeService.deleteDraft(id, authentication.getName(), request.getRemoteAddr());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(IllegalArgumentException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    @ExceptionHandler({IllegalStateException.class, DuplicateKeyException.class})
    public ResponseEntity<Map<String, String>> handleConflict(RuntimeException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    private static ResponseEntity<Map<String, String>> error(
            HttpStatus status, RuntimeException exception) {
        return ResponseEntity.status(status).body(Map.of("error", exception.getMessage()));
    }
}
