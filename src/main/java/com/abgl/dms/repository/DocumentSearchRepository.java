package com.abgl.dms.repository;

import com.abgl.dms.documentsearch.DocumentSearchItem;
import com.abgl.dms.documentsearch.DocumentSearchRequest;
import com.abgl.dms.documentsearch.ApprovalDocumentSearchRequest;
import com.abgl.dms.documentsearch.StoredDocument;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.util.ArrayList;
import java.util.List;

@Repository
public class DocumentSearchRepository {

    private static final String FROM_AND_ACCESS = """
            FROM dms.document_master dm
            JOIN dms.document_type_master dt
              ON dt.document_type_code = dm.document_type
            JOIN dms.dms_user du
              ON LOWER(du.username) = LOWER(?)
            JOIN dms.entity_master em
              ON em.entity_code = dm.reference_code
            JOIN dms.app_metadata_droplist amd
              ON amd.md_code = dt.document_category
             AND amd.md_type = 'DOC_CATEGORY'
            WHERE EXISTS (
                SELECT 1
                FROM dms.user_document_collection udc
                JOIN dms.doc_type_collection_mapping dtcm
                  ON dtcm.collection_id = udc.collection_id
                WHERE udc.user_id = du.user_id
                  AND dtcm.document_type = dt.document_type_code
                  AND dtcm.is_active = TRUE
            )
              AND EXISTS (
                SELECT 1
                FROM dms.user_entity_visibility uev
                WHERE uev.entity_code = dm.reference_code
                  AND uev.user_code = du.username
            )
            """;

    private static final String SELECT_DOCUMENTS = """
            SELECT DISTINCT
                   dt.document_type_id,
                   dt.document_type_code,
                   dt.approval_type,
                   dt.critical_indicator,
                   dt.expiry_date_mandatory,
                   dm.image_id,
                   dm.version,
                   dm.reference_code,
                   dm.document_date,
                   dm.expiry_date,
                   dm.title,
                   dm.additional_information,
                   dm.approval_status,
                   dm.created_by AS uploaded_by,
                   dm.created_datetime AS uploaded_on,
                   dm.doc_store_path,
                   dm.doc_file_name,
                   dm.doc_size,
                   dm.doc_actual_file_name,
                   em.entity_name,
                   dt.document_type_name,
                   dt.retention_period_value,
                   dt.master_retention_code,
                   dt.physical_storage_required,
                   dm.version = (
                       SELECT MAX(latest.version) FROM dms.document_master latest
                        WHERE latest.image_id = dm.image_id
                   ) AS latest_version,
                   (SELECT vd.doc_vault_status FROM dms.vault_document_mst vd
                     WHERE vd.image_id = dm.image_id) AS vault_status,
                   EXISTS (
                       SELECT 1 FROM dms.vault_document_wb vwb
                        WHERE vwb.image_id = dm.image_id
                          AND vwb.workflow_status IN ('D', 'P')
                   ) AS vault_workflow_pending,
                   amd.md_desc AS category_description,
                   (CURRENT_DATE - dm.created_datetime::date)::int AS day_pending,
                   (dm.expiry_date - CURRENT_DATE)::int AS days_remaining
            """ + FROM_AND_ACCESS;

    private static final String COUNT_DOCUMENTS =
            "SELECT COUNT(DISTINCT dm.document_id) " + FROM_AND_ACCESS;

    private static final String FIND_VISIBLE_DOCUMENT_FILE = """
            SELECT dm.image_id,
                   dm.version,
                   dm.doc_store_path,
                   dm.doc_file_name,
                   dm.doc_actual_file_name,
                   dm.doc_extension
            FROM dms.document_master dm
            JOIN dms.document_type_master dt
              ON dt.document_type_code = dm.document_type
            JOIN dms.dms_user du
              ON LOWER(du.username) = LOWER(?)
            WHERE dm.image_id = ?
              AND dm.version = ?
              AND EXISTS (
                  SELECT 1
                  FROM dms.user_document_collection udc
                  JOIN dms.doc_type_collection_mapping dtcm
                    ON dtcm.collection_id = udc.collection_id
                  WHERE udc.user_id = du.user_id
                    AND dtcm.document_type = dt.document_type_code
                    AND dtcm.is_active = TRUE
              )
              AND EXISTS (
                  SELECT 1
                  FROM dms.user_entity_visibility uev
                  WHERE uev.entity_code = dm.reference_code
                    AND uev.user_code = du.username
              )
            """;

    private final JdbcTemplate jdbcTemplate;
    private final int approvalDays;
    private final int expiryAlertMinimumDays;
    private final int expiryAlertMaximumDays;

    public DocumentSearchRepository(
            JdbcTemplate jdbcTemplate,
            @Value("${document.approval.days:3}") int approvalDays,
            @Value("${document.expiry.alert.minimum-days:30}") int expiryAlertMinimumDays,
            @Value("${document.expiry.alert.maximum-days:90}") int expiryAlertMaximumDays) {
        this.jdbcTemplate = jdbcTemplate;
        if (approvalDays < 0) {
            throw new IllegalArgumentException("Document approval days must not be negative");
        }
        if (expiryAlertMinimumDays < 0 || expiryAlertMaximumDays < expiryAlertMinimumDays) {
            throw new IllegalArgumentException("Expiry alert periods must be non-negative and maximum >= minimum");
        }
        this.approvalDays = approvalDays;
        this.expiryAlertMinimumDays = expiryAlertMinimumDays;
        this.expiryAlertMaximumDays = expiryAlertMaximumDays;
    }

    public long countVisibleDocuments(String username, DocumentSearchRequest request) {
        QueryParts query = filterQuery(username, request);
        Long count = jdbcTemplate.queryForObject(
                COUNT_DOCUMENTS + query.whereClause(), Long.class, query.parameters().toArray());
        return count == null ? 0 : count;
    }

    public long countVisibleExpiryTrackingDocuments(String username, DocumentSearchRequest request) {
        QueryParts query = filterQuery(username, request, null, true);
        Long count = jdbcTemplate.queryForObject(
                COUNT_DOCUMENTS + query.whereClause(), Long.class, query.parameters().toArray());
        return count == null ? 0 : count;
    }

    public List<DocumentSearchItem> searchVisibleDocuments(
            String username, DocumentSearchRequest request, int pageSize, long offset) {
        return searchDocuments(username, request, null, pageSize, offset, SELECT_DOCUMENTS);
    }

    public List<DocumentSearchItem> searchVisibleExpiryTrackingDocuments(
            String username, DocumentSearchRequest request, int pageSize, long offset) {
        return searchDocuments(username, request, null, pageSize, offset, SELECT_DOCUMENTS, true);
    }

    public long countVisibleApprovalDocuments(String username, ApprovalDocumentSearchRequest request) {
        QueryParts query = approvalFilterQuery(username, request);
        Long count = jdbcTemplate.queryForObject(
                COUNT_DOCUMENTS + query.whereClause(), Long.class, query.parameters().toArray());
        return count == null ? 0 : count;
    }

    public List<DocumentSearchItem> searchVisibleApprovalDocuments(
            String username, ApprovalDocumentSearchRequest request, int pageSize, long offset) {
        return searchDocuments(
                username,
                toDocumentSearchRequest(request),
                request.submittedBy(),
                pageSize,
                offset,
                SELECT_APPROVAL_DOCS);
    }

    private List<DocumentSearchItem> searchDocuments(
            String username,
            DocumentSearchRequest request,
            String submittedBy,
            int pageSize,
            long offset,
            String selectQuery) {
        return searchDocuments(username, request, submittedBy, pageSize, offset, selectQuery, false);
    }

    private List<DocumentSearchItem> searchDocuments(
            String username,
            DocumentSearchRequest request,
            String submittedBy,
            int pageSize,
            long offset,
            String selectQuery,
            boolean expiryTracking) {
        QueryParts query = filterQuery(username, request, submittedBy, expiryTracking);
        List<Object> parameters = new ArrayList<>(query.parameters());
        parameters.add(pageSize);
        parameters.add(offset);
        return jdbcTemplate.query(
                selectQuery + query.whereClause() + "\n"
                        + """
                          ORDER BY dm.created_datetime DESC, dm.image_id DESC, dm.version DESC
                          LIMIT ? OFFSET ?
                          """,
                (resultSet, rowNumber) -> {
                    Integer daysRemaining = resultSet.getObject("days_remaining", Integer.class);
                    return new DocumentSearchItem(
                            resultSet.getLong("document_type_id"),
                            resultSet.getString("document_type_code"),
                            resultSet.getString("approval_type"),
                            resultSet.getBoolean("critical_indicator"),
                            resultSet.getBoolean("expiry_date_mandatory"),
                            resultSet.getLong("image_id"),
                            resultSet.getInt("version"),
                            resultSet.getString("reference_code"),
                            resultSet.getObject("document_date", java.time.LocalDate.class),
                            resultSet.getObject("expiry_date", java.time.LocalDate.class),
                            resultSet.getString("title"),
                            resultSet.getString("additional_information"),
                            resultSet.getString("approval_status"),
                            resultSet.getString("uploaded_by"),
                            resultSet.getObject("uploaded_on", java.time.OffsetDateTime.class),
                            resultSet.getString("doc_store_path"),
                            resultSet.getString("doc_file_name"),
                            resultSet.getObject("doc_size", Long.class),
                            resultSet.getString("doc_actual_file_name"),
                            resultSet.getString("entity_name"),
                            resultSet.getString("document_type_name"),
                            resultSet.getBigDecimal("retention_period_value"),
                            resultSet.getString("master_retention_code"),
                            resultSet.getBoolean("physical_storage_required"),
                            resultSet.getBoolean("latest_version"),
                            resultSet.getString("vault_status"),
                            resultSet.getBoolean("vault_workflow_pending"),
                            resultSet.getString("category_description"),
                            resultSet.getInt("day_pending"),
                            resultSet.getInt("day_pending") > approvalDays,
                            daysRemaining,
                            expiryStatus(daysRemaining));
                },
                parameters.toArray());
    }

    private String expiryStatus(Integer daysRemaining) {
        if (daysRemaining == null) {
            return "NE";
        }
        if (daysRemaining <= 0) {
            return "OE";
        }
        if (daysRemaining <= expiryAlertMinimumDays) {
            return "ES";
        }
        if (daysRemaining <= expiryAlertMaximumDays) {
            return "DS";
        }
        return "VE";
    }

    private static final String SELECT_APPROVAL_DOCS = SELECT_DOCUMENTS.replace(
            "(CURRENT_DATE - dm.created_datetime::date)::int AS day_pending",
            "GREATEST("
                    + "0,"
                    + " (CURRENT_DATE - COALESCE(dm.updated_datetime, dm.created_datetime)::date)::int"
                    + ") AS day_pending");

    public java.util.Optional<StoredDocument> findVisibleDocumentFile(
            String username, long imageId, int version) {
        List<StoredDocument> documents = jdbcTemplate.query(
                FIND_VISIBLE_DOCUMENT_FILE,
                (resultSet, rowNumber) -> new StoredDocument(
                        resultSet.getLong("image_id"),
                        resultSet.getInt("version"),
                        resultSet.getString("doc_store_path"),
                        resultSet.getString("doc_file_name"),
                        resultSet.getString("doc_actual_file_name"),
                        resultSet.getString("doc_extension")
                ),
                username, imageId, version);
        return documents.stream().findFirst();
    }

    private QueryParts filterQuery(String username, DocumentSearchRequest request) {
        return filterQuery(username, request, null, false);
    }

    private QueryParts approvalFilterQuery(String username, ApprovalDocumentSearchRequest request) {
        return filterQuery(
                username, toDocumentSearchRequest(request), request.submittedBy(), false);
    }

    private QueryParts filterQuery(
            String username,
            DocumentSearchRequest request,
            String submittedBy,
            boolean expiryTracking) {
        StringBuilder where = new StringBuilder();
        List<Object> parameters = new ArrayList<>();
        parameters.add(username);

        if (expiryTracking) {
            where.append(" AND dm.expiry_date IS NOT NULL");
        }
        addExactFilter(where, parameters, "dm.reference_code", request.referenceCode());
        addExactFilter(where, parameters, "dt.document_category", request.categoryCode());
        addExactFilter(where, parameters, "dt.document_type_code", request.documentTypeCode());
        addTitleFilter(where, parameters, request.title());
        addUploadDateRange(where, parameters, request.uploadDateFrom(), request.uploadDateTo());
        addDateRange(where, parameters, "dm.document_date",
                request.documentDateFrom(), request.documentDateTo());
        addDateRange(where, parameters, "dm.expiry_date",
                request.expiryDateFrom(), request.expiryDateTo());
        if (request.maxDaysRemaining() != null) {
            where.append(" AND (dm.expiry_date - CURRENT_DATE) <= ?");
            parameters.add(request.maxDaysRemaining());
        }
        addExpiryStatusFilter(where, parameters, request.expiryStatus());
        addExactFilter(where, parameters, "dm.approval_status", request.status());
        addCaseInsensitiveExactFilter(where, parameters, "dm.created_by", submittedBy);
        return new QueryParts(where.toString(), parameters);
    }

    private void addCaseInsensitiveExactFilter(
            StringBuilder where, List<Object> parameters, String column, String value) {
        if (value != null && !value.isBlank()) {
            where.append(" AND LOWER(").append(column).append(") = LOWER(?)");
            parameters.add(value.trim());
        }
    }

    private void addExpiryStatusFilter(
            StringBuilder where, List<Object> parameters, String expiryStatus) {
        if (expiryStatus == null || expiryStatus.isBlank()) {
            return;
        }
        switch (expiryStatus.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "DS" -> {
                where.append(" AND (dm.expiry_date - CURRENT_DATE) > ?")
                        .append(" AND (dm.expiry_date - CURRENT_DATE) <= ?");
                parameters.add(expiryAlertMinimumDays);
                parameters.add(expiryAlertMaximumDays);
            }
            case "ES" -> {
                where.append(" AND (dm.expiry_date - CURRENT_DATE) > 0")
                        .append(" AND (dm.expiry_date - CURRENT_DATE) <= ?");
                parameters.add(expiryAlertMinimumDays);
            }
            case "VE" -> {
                where.append(" AND (dm.expiry_date - CURRENT_DATE) > ?");
                parameters.add(expiryAlertMaximumDays);
            }
            case "NE" -> where.append(" AND dm.expiry_date IS NULL");
            case "OE" -> where.append(" AND (dm.expiry_date - CURRENT_DATE) <= 0");
            default -> throw new IllegalArgumentException(
                    "Expiry status must be one of DS, ES, VE, NE, or OE");
        }
    }

    private DocumentSearchRequest toDocumentSearchRequest(ApprovalDocumentSearchRequest request) {
        return new DocumentSearchRequest(
                request.referenceCode(),
                request.categoryCode(),
                request.documentTypeCode(),
                request.title(),
                request.uploadDateFrom(),
                request.uploadDateTo(),
                request.documentDateFrom(),
                request.documentDateTo(),
                request.expiryDateFrom(),
                request.expiryDateTo(),
                request.statusCode(),
                request.page(),
                request.pageSize());
    }

    private void addExactFilter(
            StringBuilder where, List<Object> parameters, String column, String value) {
        if (value != null && !value.isBlank()) {
            where.append(" AND ").append(column).append(" = ?");
            parameters.add(value.trim());
        }
    }

    private void addTitleFilter(StringBuilder where, List<Object> parameters, String title) {
        if (title != null && !title.isBlank()) {
            where.append(" AND dm.title ILIKE ? ESCAPE '\\'");
            parameters.add("%" + escapeLikePattern(title.trim()) + "%");
        }
    }

    private void addUploadDateRange(
            StringBuilder where, List<Object> parameters, java.time.LocalDate from, java.time.LocalDate to) {
        if (from != null) {
            where.append(" AND dm.created_datetime >= ?::date");
            parameters.add(Date.valueOf(from));
        }
        if (to != null) {
            where.append(" AND dm.created_datetime < (?::date + INTERVAL '1 day')");
            parameters.add(Date.valueOf(to));
        }
    }

    private void addDateRange(
            StringBuilder where,
            List<Object> parameters,
            String column,
            java.time.LocalDate from,
            java.time.LocalDate to) {
        if (from != null) {
            where.append(" AND ").append(column).append(" >= ?");
            parameters.add(Date.valueOf(from));
        }
        if (to != null) {
            where.append(" AND ").append(column).append(" <= ?");
            parameters.add(Date.valueOf(to));
        }
    }

    private String escapeLikePattern(String value) {
        return value.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private record QueryParts(String whereClause, List<Object> parameters) {}
}
