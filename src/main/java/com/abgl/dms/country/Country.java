package com.abgl.dms.country;

import com.fasterxml.jackson.annotation.JsonProperty;

public record Country(
        @JsonProperty("country_code") String code,
        @JsonProperty("country_name") String name
) {}
