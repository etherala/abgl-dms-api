package com.abgl.dms.dashboard;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class DashboardService {

    private static final String ALL_CENTERS = "ALL";
    private static final Pattern CENTER_CODE = Pattern.compile("[A-Za-z0-9_-]{1,50}");

    private final DashboardRepository repository;

    public DashboardService(DashboardRepository repository) {
        this.repository = repository;
    }

    public List<Map<String, Object>> getAdminCenters(String username) {
        return repository.findAdminCenters(username);
    }

    public Map<String, Object> getKpis(String username, String adminCenterId) {
        return repository.findKpis(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getDocumentsByType(String username, String adminCenterId) {
        return repository.findDocumentsByType(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getApprovalStatus(String username, String adminCenterId) {
        return repository.findApprovalStatus(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getExpiryStatus(String username, String adminCenterId) {
        return repository.findExpiryStatus(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getRecentDocuments(String username, String adminCenterId) {
        return repository.findRecentDocuments(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getUpcomingExpiry(String username, String adminCenterId) {
        return repository.findUpcomingExpiry(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getMyTasks(String username, String adminCenterId) {
        return repository.findMyTasks(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getRecentActivity(String username, String adminCenterId) {
        return repository.findRecentActivity(username, authorizedCenter(username, adminCenterId));
    }

    public Map<String, Object> getRefreshInfo(String username, String adminCenterId) {
        return repository.findRefreshInfo(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getMenuPermissions(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("username is required");
        }
        return repository.findMenuPermissions(username);
    }

    public List<Map<String, Object>> getBankInterfaceStatus() {
        return repository.findBankInterfaceStatus();
    }

    public Map<String, Object> getVaultKpis(String username, String adminCenterId) {
        return repository.findVaultKpis(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getVaultStatus(String username, String adminCenterId) {
        return repository.findVaultStatus(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getVaultPhysicalTypes(String username, String adminCenterId) {
        return repository.findVaultPhysicalTypes(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getVaultRetrievalTracking(String username, String adminCenterId) {
        return repository.findVaultRetrievalTracking(username, authorizedCenter(username, adminCenterId));
    }

    public List<Map<String, Object>> getVaultRecentActivity(String username, String adminCenterId) {
        return repository.findVaultRecentActivity(username, authorizedCenter(username, adminCenterId));
    }

    public DashboardGridPage getVaultGridPage(
            String username,
            String adminCenterId,
            VaultDashboardGrid grid,
            DashboardGridRequest request) {
        return repository.findVaultGridPage(
                grid, username, authorizedCenter(username, adminCenterId), request);
    }

    public Map<String, Object> getDashboard(String username, String adminCenterId) {
        String center = authorizedCenter(username, adminCenterId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kpis", repository.findKpis(username, center));
        result.put("documents_by_type", repository.findDocumentsByType(username, center));
        result.put("approval_status", repository.findApprovalStatus(username, center));
        result.put("expiry_status", repository.findExpiryStatus(username, center));
        result.put("recent_documents", repository.findRecentDocuments(username, center));
        result.put("upcoming_expiry", repository.findUpcomingExpiry(username, center));
        result.put("my_tasks", repository.findMyTasks(username, center));
        result.put("recent_activity", repository.findRecentActivity(username, center));
        result.put("refresh_info", repository.findRefreshInfo(username, center));
        result.put("menu_permissions", repository.findMenuPermissions(username));
        return result;
    }

    private String authorizedCenter(String username, String requestedCenterId) {
        if (requestedCenterId == null || requestedCenterId.isBlank()) {
            throw new IllegalArgumentException("adminCenterId is required");
        }
        String centerId = requestedCenterId.trim();
        if (ALL_CENTERS.equalsIgnoreCase(centerId)) {
            return ALL_CENTERS;
        }
        if (!CENTER_CODE.matcher(centerId).matches()) {
            throw new IllegalArgumentException("Invalid adminCenterId");
        }
        if (!repository.isAdminCenterAssigned(username, centerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin center is not assigned to the authenticated user");
        }
        return centerId;
    }
}
