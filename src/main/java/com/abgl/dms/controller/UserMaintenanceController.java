package com.abgl.dms.controller;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.country.Country;
import com.abgl.dms.metadata.MetadataDropListItem;
import com.abgl.dms.usermaintenance.RoleLookupItem;
import com.abgl.dms.usermaintenance.UserMaintenanceInput;
import com.abgl.dms.usermaintenance.UserMaintenancePage;
import com.abgl.dms.usermaintenance.UserMaintenanceRecord;
import com.abgl.dms.usermaintenance.UserMaintenanceRejection;
import com.abgl.dms.usermaintenance.UserMaintenanceSearch;
import com.abgl.dms.usermaintenance.UserMaintenanceService;
import com.abgl.dms.usermaintenance.UserMaintenanceSummary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.servlet.http.HttpServletRequest;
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
@RequestMapping("/api/users/maintenance")
@Validated
public class UserMaintenanceController {

    private final UserMaintenanceService service;

    public UserMaintenanceController(UserMaintenanceService service) {
        this.service = service;
    }

    @PostMapping("/search")
    public UserMaintenancePage search(@Valid @RequestBody UserMaintenanceSearch search) {
        return service.search(search);
    }

    @GetMapping("/records/{userId}")
    public UserMaintenanceRecord getRecord(@PathVariable @NotBlank @Size(max = 15) String userId) {
        return service.getRecord(userId);
    }

    @GetMapping("/records/{userId}/approved")
    public UserMaintenanceRecord getApprovedRecord(
            @PathVariable @NotBlank @Size(max = 15) String userId) {
        return service.getApprovedRecord(userId);
    }

    @GetMapping("/records/{userId}/history")
    public Map<String, List<UserMaintenanceRecord>> getHistory(
            @PathVariable @NotBlank @Size(max = 15) String userId) {
        return Map.of("items", service.getHistory(userId));
    }

    @GetMapping("/records/{userId}/audit")
    public List<AppAuditItem> getAudit(
            @PathVariable @NotBlank @Size(max = 15) String userId) {
        return service.getAudit(userId);
    }

    @PostMapping("/records")
    public UserMaintenanceRecord createDraft(
            Authentication authentication,
            @Valid @RequestBody UserMaintenanceInput input,
            HttpServletRequest request) {
        return service.createDraft(input, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/records/{userId}/draft")
    public UserMaintenanceRecord createEditDraft(
            Authentication authentication,
            @PathVariable @NotBlank @Size(max = 15) String userId,
            @Valid @RequestBody UserMaintenanceInput input,
            HttpServletRequest request) {
        return service.createEditDraft(userId, input, authentication.getName(), request.getRemoteAddr());
    }

    @PutMapping("/workbench/{userId}/draft")
    public UserMaintenanceRecord updateDraft(
            Authentication authentication,
            @PathVariable @NotBlank @Size(max = 15) String userId,
            @Valid @RequestBody UserMaintenanceInput input,
            HttpServletRequest request) {
        return service.updateDraft(userId, input, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/workbench/{userId}/submit")
    public UserMaintenanceRecord submit(
            Authentication authentication,
            @PathVariable @NotBlank @Size(max = 15) String userId,
            HttpServletRequest request) {
        return service.submit(userId, authentication.getName(), request.getRemoteAddr());
    }

    @GetMapping("/pending")
    public Map<String, List<UserMaintenanceSummary>> getPending() {
        return Map.of("items", service.getPending());
    }

    @PostMapping("/workbench/{userId}/approve")
    public UserMaintenanceRecord approve(
            Authentication authentication,
            @PathVariable @NotBlank @Size(max = 15) String userId,
            HttpServletRequest request) {
        return service.approve(userId, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/workbench/{userId}/reject")
    public UserMaintenanceRecord reject(
            Authentication authentication,
            @PathVariable @NotBlank @Size(max = 15) String userId,
            @Valid @RequestBody UserMaintenanceRejection rejection,
            HttpServletRequest request) {
        return service.reject(userId, authentication.getName(), rejection.reason(), request.getRemoteAddr());
    }

    @DeleteMapping("/workbench/{userId}")
    public UserMaintenanceRecord deleteDraft(
            Authentication authentication,
            @PathVariable @NotBlank @Size(max = 15) String userId,
            HttpServletRequest request) {
        return service.deleteDraft(userId, authentication.getName(), request.getRemoteAddr());
    }

    @PostMapping("/records/{userId}/deactivation-draft")
    public UserMaintenanceRecord createDeactivationDraft(
            Authentication authentication,
            @PathVariable @NotBlank @Size(max = 15) String userId,
            HttpServletRequest request) {
        return service.createDeactivationDraft(userId, authentication.getName(), request.getRemoteAddr());
    }

    @GetMapping("/user-id-availability")
    public Map<String, Boolean> checkUserIdAvailability(
            @RequestParam("user_id") @NotBlank @Size(max = 15) String userId) {
        return Map.of("available", service.isUserIdAvailable(userId));
    }

    @GetMapping("/lookups/roles")
    public Map<String, List<RoleLookupItem>> getRoles() {
        return Map.of("items", service.getRoles());
    }

    @GetMapping("/lookups/countries")
    public Map<String, List<Country>> getCountries() {
        return Map.of("items", service.getCountries());
    }

    @GetMapping("/lookups/collections")
    public Map<String, List<MetadataDropListItem>> getCollections() {
        return Map.of("items", service.getCollections());
    }

    @GetMapping("/lookups/report-groups")
    public Map<String, List<MetadataDropListItem>> getReportGroups() {
        return Map.of("items", service.getReportGroups());
    }

    @GetMapping("/lookups/admin-centers")
    public Map<String, List<MetadataDropListItem>> getAdminCenters() {
        return Map.of("items", service.getAdminCenters());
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
