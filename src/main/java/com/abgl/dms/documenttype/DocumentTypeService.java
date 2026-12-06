package com.abgl.dms.documenttype;

import com.abgl.dms.audit.AppAuditItem;
import com.abgl.dms.audit.AppAuditService;
import com.abgl.dms.metadata.MetadataDropListItem;
import com.abgl.dms.metadata.MetadataDropListService;
import com.abgl.dms.repository.DocumentTypeMaintenanceRepository;
import com.abgl.dms.repository.DocumentTypeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class DocumentTypeService {

    private static final String CATEGORY_TYPE = "DOC_CATEGORY";
    private static final String COLLECTION_TYPE = "DOC_COLLECTION";
    private static final Set<String> STATUSES = Set.of("I", "P", "R", "A");
    private static final Set<String> APPROVAL_TYPES = Set.of("AUTO", "MAKER_CHECKER");
    private static final Set<String> RETENTION_UNITS = Set.of("D", "M", "Y", "P");

    private final DocumentTypeRepository documentTypeRepository;
    private final DocumentTypeMaintenanceRepository maintenanceRepository;
    private final MetadataDropListService metadataDropListService;
    private final AppAuditService appAuditService;

    public DocumentTypeService(
            DocumentTypeRepository documentTypeRepository,
            DocumentTypeMaintenanceRepository maintenanceRepository,
            MetadataDropListService metadataDropListService,
            AppAuditService appAuditService) {
        this.documentTypeRepository = documentTypeRepository;
        this.maintenanceRepository = maintenanceRepository;
        this.metadataDropListService = metadataDropListService;
        this.appAuditService = appAuditService;
    }

    public List<DocumentType> getActiveByCategory(String categoryCode) {
        return documentTypeRepository.findActiveByCategory(categoryCode);
    }

    public DocumentTypeMaintenancePage search(DocumentTypeMaintenanceSearch search) {
        String status = clean(search.status());
        if (status != null) {
            status = status.toUpperCase(Locale.ROOT);
            if (!STATUSES.contains(status)) {
                throw new IllegalArgumentException("Unsupported document type status");
            }
        }
        DocumentTypeMaintenanceSearch normalized = new DocumentTypeMaintenanceSearch(
                clean(search.documentTypeCode()), clean(search.documentCategory()),
                clean(search.documentTypeName()), status, search.isActive(),
                search.page(), search.size());
        return maintenanceRepository.search(normalized,
                search.page() == null ? 0 : search.page(),
                search.size() == null ? 25 : search.size());
    }

    public DocumentTypeMaintenanceRecord getRecord(long id) {
        return maintenanceRepository.findRecord(id);
    }

    public DocumentTypeMaintenanceRecord getApprovedRecord(long id) {
        return maintenanceRepository.findApprovedRecord(id);
    }

    public DocumentTypeMaintenanceRecord getWorkbench(long id) {
        return maintenanceRepository.findWorkbench(id);
    }

    public List<DocumentTypeMaintenanceRecord> getHistory(long id) {
        return maintenanceRepository.findHistory(id);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord createDraft(
            DocumentTypeMaintenanceInput input, String username, String ipAddress) {
        return maintenanceRepository.createDraft(normalizeAndValidate(input), username, ipAddress);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord createEditDraft(
            long id, DocumentTypeMaintenanceInput input, String username, String ipAddress) {
        return maintenanceRepository.createEditDraft(id, normalizeAndValidate(input), username, ipAddress);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord updateDraft(
            long id, DocumentTypeMaintenanceInput input, String username, String ipAddress) {
        return maintenanceRepository.updateDraft(id, normalizeAndValidate(input), username, ipAddress);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord submit(long id, String username, String ipAddress) {
        return maintenanceRepository.submit(id, username, ipAddress);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord updateApproved(
            long id, DocumentTypeMaintenanceInput input, String username, String ipAddress) {
        return maintenanceRepository.updateApproved(id, normalizeAndValidate(input), username, ipAddress);
    }

    public List<DocumentTypeMaintenanceRecord> getPending() {
        return maintenanceRepository.findPending();
    }

    @Transactional
    public DocumentTypeMaintenanceRecord approve(long id, String username, String ipAddress) {
        return maintenanceRepository.approve(id, username, ipAddress);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord reject(
            long id, String username, String reason, String ipAddress) {
        String normalizedReason = clean(reason);
        if (normalizedReason == null) {
            throw new IllegalArgumentException("reason is required");
        }
        return maintenanceRepository.reject(id, username, normalizedReason, ipAddress);
    }

    @Transactional
    public DocumentTypeMaintenanceRecord deleteDraft(long id, String username, String ipAddress) {
        return maintenanceRepository.deleteDraft(id, username, ipAddress);
    }

    public List<AppAuditItem> getAudit(long id) {
        return appAuditService.getAudit(
                "DOCUMENT_TYPE_MAINTENANCE", List.of(Long.toString(id), "WB:" + id));
    }

    private DocumentTypeMaintenanceInput normalizeAndValidate(DocumentTypeMaintenanceInput input) {
        if (input == null) {
            throw new IllegalArgumentException("Document type input is required");
        }
        String category = required(input.documentCategory(), "documentCategory");
        List<MetadataDropListItem> categories = metadataDropListService.getValues(CATEGORY_TYPE);
        String normalizedCategory = categories.stream()
                .filter(item -> item.code().equalsIgnoreCase(category))
                .map(MetadataDropListItem::code)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unsupported document category"));

        String approvalType = required(input.approvalType(), "approvalType")
                .toUpperCase(Locale.ROOT);
        if (!APPROVAL_TYPES.contains(approvalType)) {
            throw new IllegalArgumentException("approvalType must be AUTO or MAKER_CHECKER");
        }
        String retentionUnit = normalizeRetentionUnit(input.retentionPeriodUnit());
        List<String> collectionIds = normalizeCollectionIds(input.collectionIds());
        boolean expiryTracking = Boolean.TRUE.equals(input.expiryTrackingIndicator());
        boolean expiryMandatory = Boolean.TRUE.equals(input.expiryDateMandatory());
        if (expiryMandatory && !expiryTracking) {
            throw new IllegalArgumentException(
                    "expiryDateMandatory requires expiryTrackingIndicator to be true");
        }

        return new DocumentTypeMaintenanceInput(
                required(input.documentTypeCode(), "documentTypeCode"),
                normalizedCategory,
                required(input.documentTypeName(), "documentTypeName"),
                clean(input.description()),
                input.retentionPeriodValue(),
                retentionUnit,
                clean(input.masterRetentionCode()),
                Boolean.TRUE.equals(input.criticalIndicator()),
                approvalType,
                expiryTracking,
                expiryMandatory,
                input.advanceWarningDays(),
                input.escalationDays(),
                Boolean.TRUE.equals(input.physicalStorageRequired()),
                clean(input.defaultStorageType()),
                input.isActive() == null || input.isActive(),
                collectionIds);
    }

    private List<String> normalizeCollectionIds(List<String> collectionIds) {
        if (collectionIds == null) {
            throw new IllegalArgumentException("collectionIds is required");
        }
        if (collectionIds.isEmpty()) {
            return List.of();
        }
        List<MetadataDropListItem> availableCollections =
                metadataDropListService.getValues(COLLECTION_TYPE);
        java.util.Map<String, String> canonicalCodes = availableCollections.stream()
                .collect(java.util.stream.Collectors.toMap(
                        item -> item.code().toUpperCase(Locale.ROOT),
                        MetadataDropListItem::code,
                        (first, ignored) -> first));
        java.util.Map<String, String> normalized = new java.util.LinkedHashMap<>();
        for (String collectionId : collectionIds) {
            String value = required(collectionId, "collectionIds");
            String canonical = canonicalCodes.get(value.toUpperCase(Locale.ROOT));
            if (canonical == null) {
                throw new IllegalArgumentException("Unsupported document collection: " + value);
            }
            normalized.putIfAbsent(canonical.toUpperCase(Locale.ROOT), canonical);
        }
        return List.copyOf(normalized.values());
    }

    private static String normalizeRetentionUnit(String unit) {
        String value = clean(unit);
        if (value == null) {
            return null;
        }
        String normalized = value.toUpperCase(Locale.ROOT);
        normalized = switch (normalized) {
            case "DAYS" -> "D";
            case "MONTHS" -> "M";
            case "YEARS" -> "Y";
            case "PERMANENT" -> "P";
            default -> normalized;
        };
        if (!RETENTION_UNITS.contains(normalized)) {
            throw new IllegalArgumentException("Unsupported retentionPeriodUnit; use D, M, Y, or P");
        }
        return normalized;
    }

    private static String required(String value, String field) {
        String normalized = clean(value);
        if (normalized == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return normalized;
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
