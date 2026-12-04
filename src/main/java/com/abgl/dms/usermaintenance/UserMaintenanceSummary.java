package com.abgl.dms.usermaintenance;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;

public record UserMaintenanceSummary(
        @JsonProperty("user_id")
        String userId,
        @JsonProperty("employee_id")
        String employeeId,
        @JsonProperty("first_name")
        String firstName,
        @JsonProperty("last_name")
        String lastName,
        String email,
        String department,
        @JsonProperty("country_code")
        String countryCode,
        String status,
        @JsonProperty("is_active")
        Boolean isActive,
        Integer version,
        @JsonProperty("action_type")
        String actionType,
        @JsonProperty("updated_datetime")
        OffsetDateTime updatedDatetime
) {}
