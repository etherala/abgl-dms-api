package com.abgl.dms.usermaintenance;

import com.fasterxml.jackson.annotation.JsonProperty;

public record RoleLookupItem(
        @JsonProperty("role_id") long roleId,
        @JsonProperty("role_code") String roleCode,
        @JsonProperty("role_name") String roleName
) {}
