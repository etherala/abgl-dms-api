package com.abgl.dms.usermaintenance;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserAdminCenterInput(
        @JsonProperty("admin_center_id")
        @NotBlank @Size(max = 100) String adminCenterId,
        @JsonProperty("admin_center_type")
        @NotBlank @Pattern(regexp = "P|O") String adminCenterType,
        @JsonProperty("is_active")
        Boolean isActive
) {}
