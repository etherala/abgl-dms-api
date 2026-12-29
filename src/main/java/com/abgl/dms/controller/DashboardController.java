package com.abgl.dms.controller;

import com.abgl.dms.dashboard.DashboardService;
import com.abgl.dms.dashboard.DashboardGridPage;
import com.abgl.dms.dashboard.DashboardGridRequest;
import com.abgl.dms.dashboard.VaultDashboardGrid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@Validated
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/admin-centers")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getAdminCenters(Authentication authentication) {
        return noStore(Map.of("items", dashboardService.getAdminCenters(authentication.getName())));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getDashboard(
            Authentication authentication,
            @RequestParam String adminCenterId) {
        Map<String, Object> dashboard = dashboardService.getDashboard(
                authentication.getName(), adminCenterId);
        if (isAdministrator(authentication)) {
            dashboard.put("bank_interface_status", dashboardService.getBankInterfaceStatus());
        }
        return noStore(dashboard);
    }

    @GetMapping("/kpis")
    public ResponseEntity<Map<String, Object>> getKpis(
            Authentication authentication,
            @RequestParam String adminCenterId) {
        return noStore(dashboardService.getKpis(authentication.getName(), adminCenterId));
    }

    @GetMapping("/documents-by-type")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getDocumentsByType(
            Authentication authentication,
            @RequestParam String adminCenterId) {
        return noStore(Map.of("items", dashboardService.getDocumentsByType(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/approval-status")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getApprovalStatus(
            Authentication authentication,
            @RequestParam String adminCenterId) {
        return noStore(Map.of("items", dashboardService.getApprovalStatus(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/expiry-status")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getExpiryStatus(
            Authentication authentication,
            @RequestParam String adminCenterId) {
        return noStore(Map.of("items", dashboardService.getExpiryStatus(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/recent-documents")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getRecentDocuments(
            Authentication authentication,
            @RequestParam String adminCenterId) {
        return noStore(Map.of("items", dashboardService.getRecentDocuments(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/upcoming-expiry")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getUpcomingExpiry(
            Authentication authentication,
            @RequestParam String adminCenterId) {
        return noStore(Map.of("items", dashboardService.getUpcomingExpiry(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/my-tasks")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getMyTasks(
            Authentication authentication,
            @RequestParam String adminCenterId) {
        return noStore(Map.of("items", dashboardService.getMyTasks(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/recent-activity")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getRecentActivity(
            Authentication authentication,
            @RequestParam String adminCenterId) {
        return noStore(Map.of("items", dashboardService.getRecentActivity(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/refresh-info")
    public ResponseEntity<Map<String, Object>> getRefreshInfo(
            Authentication authentication,
            @RequestParam String adminCenterId) {
        return noStore(dashboardService.getRefreshInfo(authentication.getName(), adminCenterId));
    }

    @GetMapping("/menu-permissions")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getMenuPermissions(
            Authentication authentication) {
        return noStore(Map.of("items",
                dashboardService.getMenuPermissions(authentication.getName())));
    }

    @GetMapping("/bank-interface-status")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getBankInterfaceStatus(
            Authentication authentication) {
        if (!isAdministrator(authentication)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Administrator role is required");
        }
        return noStore(Map.of("items", dashboardService.getBankInterfaceStatus()));
    }

    @GetMapping("/vault/kpis")
    public ResponseEntity<Map<String, Object>> getVaultKpis(
            Authentication authentication, @RequestParam String adminCenterId) {
        return noStore(dashboardService.getVaultKpis(authentication.getName(), adminCenterId));
    }

    @GetMapping("/vault/status")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getVaultStatus(
            Authentication authentication, @RequestParam String adminCenterId) {
        return noStore(Map.of("items",
                dashboardService.getVaultStatus(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/vault/physical-types")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getVaultPhysicalTypes(
            Authentication authentication, @RequestParam String adminCenterId) {
        return noStore(Map.of("items",
                dashboardService.getVaultPhysicalTypes(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/vault/retrieval-tracking")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getVaultRetrievalTracking(
            Authentication authentication, @RequestParam String adminCenterId) {
        return noStore(Map.of("items",
                dashboardService.getVaultRetrievalTracking(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/vault/recent-activity")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> getVaultRecentActivity(
            Authentication authentication, @RequestParam String adminCenterId) {
        return noStore(Map.of("items",
                dashboardService.getVaultRecentActivity(authentication.getName(), adminCenterId)));
    }

    @GetMapping("/vault/authorized-records")
    public ResponseEntity<DashboardGridPage> getAuthorizedVaultRecords(
            Authentication authentication,
            @RequestParam String adminCenterId,
            @RequestParam(defaultValue = "0") int startRow,
            @RequestParam(defaultValue = "25") int endRow,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) String sortBy,
            @RequestParam(defaultValue = "asc") String sortDirection) {
        return noStore(getVaultGridPage(authentication, adminCenterId,
                VaultDashboardGrid.AUTHORIZED_RECORDS, startRow, endRow, search, sortBy, sortDirection));
    }

    @GetMapping("/vault/pending-registration")
    public ResponseEntity<DashboardGridPage> getVaultPendingRegistration(
            Authentication authentication,
            @RequestParam String adminCenterId,
            @RequestParam(defaultValue = "0") int startRow,
            @RequestParam(defaultValue = "25") int endRow,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) String sortBy,
            @RequestParam(defaultValue = "asc") String sortDirection) {
        return noStore(getVaultGridPage(authentication, adminCenterId,
                VaultDashboardGrid.PENDING_REGISTRATION, startRow, endRow, search, sortBy, sortDirection));
    }

    @GetMapping("/vault/outstanding-retrievals")
    public ResponseEntity<DashboardGridPage> getVaultOutstandingRetrievals(
            Authentication authentication,
            @RequestParam String adminCenterId,
            @RequestParam(defaultValue = "0") int startRow,
            @RequestParam(defaultValue = "25") int endRow,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) String sortBy,
            @RequestParam(defaultValue = "asc") String sortDirection) {
        return noStore(getVaultGridPage(authentication, adminCenterId,
                VaultDashboardGrid.OUTSTANDING_RETRIEVALS, startRow, endRow,
                search, sortBy, sortDirection));
    }

    @GetMapping("/vault/pending-approvals")
    public ResponseEntity<DashboardGridPage> getVaultPendingApprovals(
            Authentication authentication,
            @RequestParam String adminCenterId,
            @RequestParam(defaultValue = "0") int startRow,
            @RequestParam(defaultValue = "25") int endRow,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) String sortBy,
            @RequestParam(defaultValue = "asc") String sortDirection) {
        return noStore(getVaultGridPage(authentication, adminCenterId,
                VaultDashboardGrid.PENDING_APPROVALS, startRow, endRow,
                search, sortBy, sortDirection));
    }

    private DashboardGridPage getVaultGridPage(
            Authentication authentication,
            String adminCenterId,
            VaultDashboardGrid grid,
            int startRow,
            int endRow,
            String search,
            String sortBy,
            String sortDirection) {
        return dashboardService.getVaultGridPage(authentication.getName(), adminCenterId, grid,
                new DashboardGridRequest(startRow, endRow, search, sortBy, sortDirection));
    }

    private static boolean isAdministrator(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equalsIgnoreCase(authority.getAuthority())
                        || "ROLE_ADMINISTRATOR".equalsIgnoreCase(authority.getAuthority())
                        || "ROLE_SYSTEM_ADMIN".equalsIgnoreCase(authority.getAuthority()));
    }

    @org.springframework.web.bind.annotation.ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleInvalidRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
