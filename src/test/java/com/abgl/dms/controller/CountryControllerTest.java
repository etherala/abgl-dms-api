package com.abgl.dms.controller;

import com.abgl.dms.country.Country;
import com.abgl.dms.country.CountryService;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CountryControllerTest {

    @Test
    void getCountriesReturnsItemsWithCountryFieldNames() throws Exception {
        Country country = new Country("US", "United States");
        CountryService countryService = mock(CountryService.class);
        when(countryService.getCountries()).thenReturn(List.of(country));
        CountryController controller = new CountryController(countryService);

        String response = new ObjectMapper().writeValueAsString(controller.getCountries());

        assertEquals(
                "{\"items\":[{\"country_code\":\"US\",\"country_name\":\"United States\"}]}",
                response);
    }
}
