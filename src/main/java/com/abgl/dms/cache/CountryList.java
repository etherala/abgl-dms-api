package com.abgl.dms.cache;

import com.abgl.dms.country.Country;

import java.util.List;

public record CountryList(List<Country> countries) {

    public CountryList {
        countries = List.copyOf(countries);
    }
}
