package com.abgl.dms.dashboard;

import java.util.List;
import java.util.Set;

public enum VaultDashboardGrid {
    AUTHORIZED_RECORDS(
            "dms.vw_dashboard_authorized_vault v",
            List.of("v.branch_code", "v.image_id", "v.reference_code", "v.entity_name",
                    "v.document_type_name", "v.document_category", "v.title", "v.doc_vault_status",
                    "v.vault_id", "v.vault_location", "v.vault_branch", "v.vault_room",
                    "v.vault_rack", "v.vault_shelf", "v.vault_tray_code", "v.vault_tray_name"),
            Set.of("branch_code", "image_id", "document_id", "reference_code", "entity_name",
                    "document_type_name", "document_category", "title", "doc_vault_status",
                    "vault_id", "vault_location", "vault_branch", "vault_room", "vault_rack",
                    "vault_shelf", "vault_tray_code", "vault_tray_name", "vault_date"),
            "image_id", "document_id"),
    PENDING_REGISTRATION(
            "dms.vw_ui_vault_dashboard_pending_registration v",
            List.of("v.branch_code", "v.image_id", "v.reference_code", "v.entity_name",
                    "v.document_type_name", "v.document_category", "v.title",
                    "v.registration_status", "v.approved_by"),
            Set.of("branch_code", "image_id", "reference_code", "entity_name",
                    "document_type_name", "document_category", "title", "document_date",
                    "approval_status", "approved_by", "approved_datetime",
                    "days_awaiting_registration", "registration_status"),
            "approved_datetime", "image_id"),
    OUTSTANDING_RETRIEVALS(
            """
            (
                SELECT source.*,
                       CURRENT_DATE - source.retrieval_datetime::date AS days_outstanding,
                       CASE
                           WHEN source.expected_return_datetime IS NULL THEN 'MISSING_DATE'
                           WHEN source.overdue_return THEN 'OVERDUE'
                           ELSE 'DUE_FOR_RETURN'
                       END AS tracking_status
                FROM dms.vw_ui_vault_dashboard_outstanding_retrievals source
            ) v
            """,
            List.of("v.branch_code", "v.reference_code", "v.entity_name",
                    "v.document_type_name", "v.title", "v.vault_id", "v.vault_tray_name",
                    "v.doc_vault_status", "v.retrieved_by", "v.retrieval_purpose",
                    "v.tracking_status"),
            Set.of("branch_code", "branch_name", "document_id", "image_id", "image_version",
                    "reference_code", "entity_name", "document_type_code", "document_type_name",
                    "title", "vault_id", "vault_tray_code", "vault_tray_name", "doc_vault_status",
                    "retrieval_datetime", "expected_return_datetime", "retrieved_by",
                    "retrieval_purpose", "days_outstanding", "overdue_return", "days_overdue",
                    "tracking_status"),
            "expected_return_datetime", "image_id"),
    PENDING_APPROVALS(
            "dms.vw_ui_vault_dashboard_pending_approvals v",
            List.of("v.branch_code", "v.workflow_code", "v.workflow_type",
                    "v.workflow_status", "v.requested_by", "v.submitted_by"),
            Set.of("branch_code", "workflow_id", "workflow_code", "workflow_type",
                    "workflow_status", "document_count", "requested_by", "requested_datetime",
                    "submitted_by", "submitted_datetime", "days_pending"),
            "submitted_datetime", "workflow_id");

    private final String fromClause;
    private final List<String> searchColumns;
    private final Set<String> sortableColumns;
    private final String defaultSortColumn;
    private final String tieBreakColumn;

    VaultDashboardGrid(
            String fromClause,
            List<String> searchColumns,
            Set<String> sortableColumns,
            String defaultSortColumn,
            String tieBreakColumn) {
        this.fromClause = fromClause;
        this.searchColumns = searchColumns;
        this.sortableColumns = sortableColumns;
        this.defaultSortColumn = defaultSortColumn;
        this.tieBreakColumn = tieBreakColumn;
    }

    String fromClause() {
        return fromClause;
    }

    List<String> searchColumns() {
        return searchColumns;
    }

    boolean supportsSort(String column) {
        return sortableColumns.contains(column);
    }

    String defaultSortColumn() {
        return defaultSortColumn;
    }

    String tieBreakColumn() {
        return tieBreakColumn;
    }
}
