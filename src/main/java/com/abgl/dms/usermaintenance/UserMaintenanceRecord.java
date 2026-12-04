package com.abgl.dms.usermaintenance;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;
import java.util.List;

public record UserMaintenanceRecord(
        Long uid,
        @JsonProperty("user_id")
        String userId,
        @JsonProperty("employee_id")
        String employeeId,
        @JsonProperty("first_name")
        String firstName,
        @JsonProperty("middle_name")
        String middleName,
        @JsonProperty("last_name")
        String lastName,
        String email,
        @JsonProperty("department")
        String department,
        String mobile,
        String phone,
        @JsonProperty("country_code")
        String country,
        String status,
        @JsonProperty("is_active")
        Boolean isActive,
        @JsonProperty("created_by")
        String createdBy,
        @JsonProperty("created_datetime")
        OffsetDateTime createdDatetime,
        @JsonProperty("updated_by")
        String updatedBy,
        @JsonProperty("updated_datetime")
        OffsetDateTime updatedDatetime,
        @JsonProperty("archived_datetime")
        OffsetDateTime archivedDatetime,
        @JsonProperty("approved_by")
        String approvedBy,
        @JsonProperty("approved_datetime")
        OffsetDateTime approvedDatetime,
        Integer version,
        @JsonProperty("submitted_by")
        String submittedBy,
        @JsonProperty("submitted_datetime")
        OffsetDateTime submittedDatetime,
        @JsonProperty("rejected_by")
        String rejectedBy,
        @JsonProperty("rejected_datetime")
        OffsetDateTime rejectedDatetime,
        @JsonProperty("rejection_remarks")
        String rejectionRemarks,
        @JsonProperty("action_type")
        String actionType,
        @JsonProperty("is_workbench")
        boolean workbench,
        @JsonProperty("role_ids")
        List<Long> roleIds,
        @JsonProperty("collection_ids")
        List<String> collectionIds,
        @JsonProperty("report_group_ids")
        List<String> reportGroupIds,
        @JsonProperty("admin_centers")
        List<UserAdminCenterInput> adminCenters
) {
    public UserMaintenanceRecord {
        roleIds = List.copyOf(roleIds);
        collectionIds = List.copyOf(collectionIds);
        reportGroupIds = List.copyOf(reportGroupIds);
        adminCenters = List.copyOf(adminCenters);
    }
}
