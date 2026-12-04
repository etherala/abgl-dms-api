package com.abgl.dms.usermaintenance;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserMaintenanceSearch(
        @JsonProperty("user_id")
        @Size(max = 15) String userId,
        @JsonProperty("employee_id")
        @Size(max = 50) String employeeId,
        @JsonProperty("first_name")
        @Size(max = 100) String firstName,
        @JsonProperty("last_name")
        @Size(max = 100) String lastName,
        @JsonProperty("email")
        @Size(max = 254) String email,
        @JsonProperty("status")
        @Pattern(regexp = "I|P|R|A|D") String status,
        @JsonProperty("is_active")
        Boolean isActive,
        @Min(0) Integer page,
        @Min(1) @Max(100) Integer size
) {}
