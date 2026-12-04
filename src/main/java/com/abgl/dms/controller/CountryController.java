package com.abgl.dms.controller;

import com.abgl.dms.country.Country;
import com.abgl.dms.country.CountryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/countries")
public class CountryController {

    private final CountryService countryService;

    public CountryController(CountryService countryService) {
        this.countryService = countryService;
    }

    @GetMapping
    public Map<String, List<Country>> getCountries() {
        return Map.of("items", countryService.getCountries());
    }
}
