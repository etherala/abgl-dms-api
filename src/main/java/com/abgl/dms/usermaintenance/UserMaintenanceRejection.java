package com.abgl.dms.usermaintenance;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserMaintenanceRejection(
        @JsonProperty("rejection_remarks") @NotBlank @Size(max = 500) String reason) {}
