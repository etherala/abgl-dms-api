package com.abgl.dms.repository;

import com.abgl.dms.vaultworkflow.VaultDocumentPage;
import com.abgl.dms.vaultworkflow.VaultDocumentRecord;
import com.abgl.dms.vaultworkflow.VaultDocumentSearch;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Repository
public class VaultDocumentRepository {

    private static final String FROM = """
            FROM dms.vault_document_mst vd
            JOIN dms.document_master dm ON dm.image_id = vd.image_id AND dm.version = vd.image_version
            JOIN dms.document_type_master dt ON dt.document_type_code = dm.document_type
            JOIN dms.dms_user du ON LOWER(du.username) = LOWER(?)
            JOIN dms.entity_master em ON em.entity_code = dm.reference_code
            LEFT JOIN dms.vault_storage_mst vm ON vm.vault_id = vd.vault_id
            WHERE EXISTS (
                SELECT 1 FROM dms.user_document_collection udc
                JOIN dms.doc_type_collection_mapping dtcm ON dtcm.collection_id = udc.collection_id
                 WHERE udc.user_id = du.user_id AND dtcm.document_type = dt.document_type_code
                   AND dtcm.is_active = TRUE
            )
              AND EXISTS (
                SELECT 1 FROM dms.user_entity_visibility uev
                 WHERE uev.entity_code = dm.reference_code AND uev.user_code = du.username
            )
            """;

    private static final String COLUMNS = """
            vd.image_id, vd.image_version, dm.title, dm.doc_actual_file_name, dt.document_type_name,
            em.entity_name, vd.vault_id, vm.vault_tray_code, vm.vault_tray_name, vm.vault_shelf,
            vm.vault_rack, vm.vault_room, vm.vault_branch, vm.vault_location, vd.doc_vault_status,
            vd.vault_date, vd.vault_record_datetime, vd.vault_recorded_by, vd.retrieval_datetime,
            vd.expected_return_datetime, vd.retrieved_by, vd.retrieval_purpose, vd.return_datetime,
            vd.returned_by, vd.return_condition, vd.termination_datetime, vd.termination_reason,
            vd.termination_method, vd.source_organization_code, vd.destination_organization_code,
            vd.transfer_datetime, vd.transfer_reference, vd.receiving_officer, vd.received_datetime,
            vd.last_workflow_id, vd.vault_rec_version
            """;

    private final JdbcTemplate jdbcTemplate;

    public VaultDocumentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public VaultDocumentPage search(String username, VaultDocumentSearch request, int page, int size) {
        StringBuilder where = new StringBuilder(FROM);
        List<Object> parameters = new ArrayList<>();
        parameters.add(username);
        if (request.status() != null && !request.status().isBlank()) {
            where.append(" AND vd.doc_vault_status = ?");
            parameters.add(request.status().trim().toUpperCase(Locale.ROOT));
        }
        if (request.keyword() != null && !request.keyword().isBlank()) {
            where.append("""
                     AND (CAST(vd.image_id AS TEXT) ILIKE ? OR dm.title ILIKE ?
                          OR dm.doc_actual_file_name ILIKE ? OR dt.document_type_name ILIKE ?
                          OR em.entity_name ILIKE ? OR vm.vault_tray_code ILIKE ?)
                    """);
            String keyword = "%" + request.keyword().trim() + "%";
            parameters.addAll(java.util.Collections.nCopies(6, keyword));
        }
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + where, Long.class, parameters.toArray());
        List<Object> queryParams = new ArrayList<>(parameters);
        queryParams.add(size);
        queryParams.add((long) page * size);
        List<VaultDocumentRecord> items = jdbcTemplate.query(
                "SELECT " + COLUMNS + " " + where
                        + " ORDER BY vd.updated_datetime DESC NULLS LAST, vd.image_id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new VaultDocumentRecord(
                        rs.getLong("image_id"), rs.getInt("image_version"), rs.getString("title"),
                        rs.getString("doc_actual_file_name"), rs.getString("document_type_name"),
                        rs.getString("entity_name"), rs.getObject("vault_id", Long.class),
                        rs.getString("vault_tray_code"), rs.getString("vault_tray_name"),
                        rs.getString("vault_shelf"), rs.getString("vault_rack"), rs.getString("vault_room"),
                        rs.getString("vault_branch"), rs.getString("vault_location"),
                        rs.getString("doc_vault_status"), rs.getObject("vault_date", java.time.LocalDate.class),
                        rs.getObject("vault_record_datetime", OffsetDateTime.class),
                        rs.getString("vault_recorded_by"), rs.getObject("retrieval_datetime", OffsetDateTime.class),
                        rs.getObject("expected_return_datetime", OffsetDateTime.class), rs.getString("retrieved_by"),
                        rs.getString("retrieval_purpose"), rs.getObject("return_datetime", OffsetDateTime.class),
                        rs.getString("returned_by"), rs.getString("return_condition"),
                        rs.getObject("termination_datetime", OffsetDateTime.class), rs.getString("termination_reason"),
                        rs.getString("termination_method"), rs.getString("source_organization_code"),
                        rs.getString("destination_organization_code"), rs.getObject("transfer_datetime", OffsetDateTime.class),
                        rs.getString("transfer_reference"), rs.getString("receiving_officer"),
                        rs.getObject("received_datetime", OffsetDateTime.class),
                        rs.getObject("last_workflow_id", Long.class), rs.getInt("vault_rec_version")),
                queryParams.toArray());
        return new VaultDocumentPage(items, total == null ? 0 : total, page, size);
    }

    public void validateVisibleDocument(String username, long imageId) {
        Boolean visible = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM dms.vault_document_mst vd
                    JOIN dms.document_master dm ON dm.image_id = vd.image_id AND dm.version = vd.image_version
                    JOIN dms.document_type_master dt ON dt.document_type_code = dm.document_type
                    JOIN dms.dms_user du ON LOWER(du.username) = LOWER(?)
                    WHERE vd.image_id = ?
                      AND EXISTS (
                          SELECT 1 FROM dms.user_document_collection udc
                          JOIN dms.doc_type_collection_mapping dtcm ON dtcm.collection_id = udc.collection_id
                          WHERE udc.user_id = du.user_id AND dtcm.document_type = dt.document_type_code
                            AND dtcm.is_active = TRUE
                      )
                      AND EXISTS (
                          SELECT 1 FROM dms.user_entity_visibility uev
                          WHERE uev.entity_code = dm.reference_code AND uev.user_code = du.username
                      )
                )
                """, Boolean.class, username, imageId);
        if (!Boolean.TRUE.equals(visible)) throw new java.util.NoSuchElementException("Vault document not found");
    }
}
