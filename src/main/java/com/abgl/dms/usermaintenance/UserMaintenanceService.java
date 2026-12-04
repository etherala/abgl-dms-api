package com.abgl.dms.usermaintenance;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.audit.AppAuditService;
import com.abgl.dms.country.Country;
import com.abgl.dms.country.CountryService;
import com.abgl.dms.metadata.MetadataDropListItem;
import com.abgl.dms.metadata.MetadataDropListService;
import com.abgl.dms.repository.UserMaintenanceRepository;
import com.abgl.dms.repository.UserRoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class UserMaintenanceService {

    private static final String COLLECTION_TYPE = "DOC_COLLECTION";
    private static final String REPORT_GROUP_TYPE = "REPORT_GROUPS";
    private static final String ADMIN_CENTER_TYPE = "ADMIN_CENTERS";
    private static final String AUDIT_WORKFLOW_TYPE = "USER_MAINTENANCE";

    private final UserMaintenanceRepository repository;
    private final UserRoleRepository roleRepository;
    private final CountryService countryService;
    private final MetadataDropListService metadataDropListService;
    private final AppAuditService appAuditService;

    public UserMaintenanceService(
            UserMaintenanceRepository repository,
            UserRoleRepository roleRepository,
            CountryService countryService,
            MetadataDropListService metadataDropListService,
            AppAuditService appAuditService) {
        this.repository = repository;
        this.roleRepository = roleRepository;
        this.countryService = countryService;
        this.metadataDropListService = metadataDropListService;
        this.appAuditService = appAuditService;
    }

    public UserMaintenancePage search(UserMaintenanceSearch search) {
        String status = search.status() == null || search.status().isBlank()
                ? null : search.status().trim().toUpperCase(Locale.ROOT);
        UserMaintenanceSearch normalized = new UserMaintenanceSearch(
                clean(search.userId()), clean(search.employeeId()), clean(search.firstName()),
                clean(search.lastName()), clean(search.email()), status, search.isActive(),
                search.page(), search.size());
        int page = search.page() == null ? 0 : search.page();
        int size = search.size() == null ? 25 : search.size();
        return repository.search(normalized, page, size);
    }

    public UserMaintenanceRecord getRecord(String userId) {
        return repository.findRecord(cleanRequired(userId, "user_id"));
    }

    public UserMaintenanceRecord getApprovedRecord(String userId) {
        return repository.findApprovedRecord(cleanRequired(userId, "user_id"));
    }

    public List<UserMaintenanceRecord> getHistory(String userId) {
        return repository.findHistory(cleanRequired(userId, "user_id"));
    }

    public List<AppAuditItem> getAudit(String userId) {
        String key = cleanRequired(userId, "user_id");
        return appAuditService.getAudit(AUDIT_WORKFLOW_TYPE, List.of(key, "WB:" + key));
    }

    @Transactional
    public UserMaintenanceRecord createDraft(
            UserMaintenanceInput input, String username, String ipAddress) {
        UserMaintenanceInput normalized = normalize(input);
        validateSelections(normalized);
        return repository.createDraft(normalized, username, ipAddress);
    }

    @Transactional
    public UserMaintenanceRecord createEditDraft(
            String userId, UserMaintenanceInput input, String username, String ipAddress) {
        String key = cleanRequired(userId, "user_id");
        UserMaintenanceInput normalized = normalize(input);
        if (!key.equals(normalized.userId())) {
            throw new IllegalArgumentException("user_id cannot be changed");
        }
        validateSelections(normalized);
        return repository.createEditDraft(key, normalized, username, ipAddress);
    }

    @Transactional
    public UserMaintenanceRecord updateDraft(
            String userId, UserMaintenanceInput input, String username, String ipAddress) {
        String key = cleanRequired(userId, "user_id");
        UserMaintenanceInput normalized = normalize(input);
        if (!key.equals(normalized.userId())) {
            throw new IllegalArgumentException("user_id cannot be changed");
        }
        validateSelections(normalized);
        return repository.updateDraft(key, normalized, username, ipAddress);
    }

    public UserMaintenanceRecord submit(String userId, String username, String ipAddress) {
        return repository.submit(cleanRequired(userId, "user_id"), username, ipAddress);
    }

    public UserMaintenanceRecord approve(String userId, String username, String ipAddress) {
        return repository.approve(cleanRequired(userId, "user_id"), username, ipAddress);
    }

    public UserMaintenanceRecord reject(
            String userId, String username, String reason, String ipAddress) {
        String normalizedReason = cleanRequired(reason, "reason");
        return repository.reject(cleanRequired(userId, "user_id"), username, normalizedReason, ipAddress);
    }

    public UserMaintenanceRecord deleteDraft(String userId, String username, String ipAddress) {
        return repository.deleteDraft(cleanRequired(userId, "user_id"), username, ipAddress);
    }

    @Transactional
    public UserMaintenanceRecord createDeactivationDraft(
            String userId, String username, String ipAddress) {
        UserMaintenanceRecord current = repository.findRecord(cleanRequired(userId, "user_id"));
        if (current.workbench()) {
            throw new IllegalStateException("Resolve the existing workbench record before deactivation");
        }
        if (!current.isActive()) {
            throw new IllegalStateException("User is already inactive");
        }
        UserMaintenanceInput input = new UserMaintenanceInput(
                current.userId(), current.employeeId(), current.firstName(), current.middleName(),
                current.lastName(), current.email(), current.department(), current.mobile(),
                current.phone(), current.country(), false, current.roleIds(), current.collectionIds(),
                current.reportGroupIds(), current.adminCenters());
        validateSelections(input);
        return repository.createEditDraft(userId, input, username, ipAddress);
    }

    public List<UserMaintenanceSummary> getPending() {
        return repository.findPending();
    }

    public List<RoleLookupItem> getRoles() {
        return roleRepository.findActiveRoles();
    }

    public List<Country> getCountries() {
        return countryService.getCountries();
    }

    public List<MetadataDropListItem> getCollections() {
        return metadataDropListService.getValues(COLLECTION_TYPE);
    }

    public List<MetadataDropListItem> getReportGroups() {
        return metadataDropListService.getValues(REPORT_GROUP_TYPE);
    }

    public List<MetadataDropListItem> getAdminCenters() {
        return metadataDropListService.getValues(ADMIN_CENTER_TYPE);
    }

    public boolean isUserIdAvailable(String userId) {
        return repository.isUserIdAvailable(cleanRequired(userId, "user_id"));
    }

    private void validateSelections(UserMaintenanceInput input) {
        List<Long> roleIds = input.roleIds() == null ? List.of() : input.roleIds();
        roleRepository.validateActiveRoles(roleIds);
        validateCodes(input.collectionIds(), getCollections(), "collection");
        validateCodes(input.reportGroupIds(), getReportGroups(), "report group");
        validateCodes(input.adminCenters().stream()
                .map(UserAdminCenterInput::adminCenterId).toList(), getAdminCenters(), "admin center");
        if (input.adminCenters().stream()
                .anyMatch(center -> !"P".equals(center.adminCenterType())
                        && !"O".equals(center.adminCenterType()))) {
            throw new IllegalArgumentException("Admin center type must be P or O");
        }

        long activePrimaryCenters = input.adminCenters().stream()
                .filter(center -> "P".equals(center.adminCenterType()))
                .filter(center -> center.isActive() == null || center.isActive())
                .count();
        if (activePrimaryCenters > 1) {
            throw new IllegalArgumentException("Only one active primary admin center is allowed");
        }
        if (input.country() != null && countryService.getCountries().stream()
                .noneMatch(country -> country.code().equalsIgnoreCase(input.country()))) {
            throw new IllegalArgumentException("Unsupported country code");
        }
    }

    private static void validateCodes(
            List<String> values, List<MetadataDropListItem> options, String label) {
        List<String> selected = values == null ? List.of() : values;
        Set<String> validCodes = options.stream().map(MetadataDropListItem::code)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        if (selected.stream().distinct().count() != selected.size()) {
            throw new IllegalArgumentException("Duplicate " + label + " selections are not allowed");
        }
        if (selected.stream().anyMatch(value -> !validCodes.contains(value))) {
            throw new IllegalArgumentException("Unsupported " + label + " selection");
        }
    }

    private static UserMaintenanceInput normalize(UserMaintenanceInput input) {
        if (input == null) {
            throw new IllegalArgumentException("User input is required");
        }
        List<UserAdminCenterInput> centers = input.adminCenters() == null
                ? List.of()
                : input.adminCenters().stream()
                .map(center -> {
                    if (center == null) {
                        throw new IllegalArgumentException("Admin center selection must not be null");
                    }
                    return new UserAdminCenterInput(
                            cleanRequired(center.adminCenterId(), "admin_center_id"),
                            cleanRequired(center.adminCenterType(), "admin_center_type")
                                    .toUpperCase(Locale.ROOT),
                            center.isActive());
                })
                .toList();
        if (centers.stream().map(UserAdminCenterInput::adminCenterId).distinct().count() != centers.size()) {
            throw new IllegalArgumentException("Duplicate admin center selections are not allowed");
        }
        return new UserMaintenanceInput(
                cleanRequired(input.userId(), "user_id"),
                clean(input.employeeId()),
                cleanRequired(input.firstName(), "first_name"),
                clean(input.middleName()),
                cleanRequired(input.lastName(), "last_name"),
                cleanRequired(input.email(), "email"),
                clean(input.department()),
                clean(input.mobile()),
                clean(input.phone()),
                clean(input.country()),
                input.isActive(),
                input.roleIds() == null ? List.of() : List.copyOf(input.roleIds()),
                cleanList(input.collectionIds()),
                cleanList(input.reportGroupIds()),
                centers);
    }

    private static List<String> cleanList(List<String> values) {
        return values == null ? List.of() : values.stream().map(String::trim).toList();
    }

    private static String cleanRequired(String value, String field) {
        String cleaned = clean(value);
        if (cleaned == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return cleaned;
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
