package com.abgl.dms.usermaintenance;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UserMaintenanceInput(
        @JsonProperty("user_id")
        @NotBlank @Size(max = 15) String userId,
        @JsonProperty("employee_id")
        @Size(max = 50) String employeeId,
        @JsonProperty("first_name")
        @NotBlank @Size(max = 100) String firstName,
        @JsonProperty("middle_name")
        @Size(max = 100) String middleName,
        @JsonProperty("last_name")
        @NotBlank @Size(max = 100) String lastName,
        @JsonProperty("email")
        @NotBlank @Email @Size(max = 254) String email,
        @JsonProperty("department")
        @Size(max = 100) String department,
        @JsonProperty("mobile")
        @Size(max = 20) String mobile,
        @JsonProperty("phone")
        @Size(max = 20) String phone,
        @JsonProperty("country_code")
        @JsonAlias("country")
        @Size(max = 100) String country,
        @JsonProperty("is_active")
        Boolean isActive,
        @JsonProperty("role_ids")
        List<@NotNull @Positive Long> roleIds,
        @JsonProperty("collection_ids")
        List<@NotBlank @Size(max = 100) String> collectionIds,
        @JsonProperty("report_group_ids")
        List<@NotBlank @Size(max = 100) String> reportGroupIds,
        @JsonProperty("admin_centers")
        List<@NotNull @Valid UserAdminCenterInput> adminCenters
) {}
