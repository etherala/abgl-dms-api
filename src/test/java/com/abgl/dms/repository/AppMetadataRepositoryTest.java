package com.abgl.dms.repository;

import com.abgl.dms.country.Country;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

class AppMetadataRepositoryTest {

    @Test
    void findCountriesReadsCountryCodeAndName() throws Exception {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("country_code")).thenReturn("US");
        when(resultSet.getString("country_name")).thenReturn("United States");
        when(jdbcTemplate.query(
                any(String.class), ArgumentMatchers.<RowMapper<Country>>any()))
                .thenAnswer(invocation -> {
                    RowMapper<Country> rowMapper = invocation.getArgument(1);
                    return List.of(rowMapper.mapRow(resultSet, 0));
                });
        AppMetadataRepository repository = new AppMetadataRepository(jdbcTemplate);

        List<Country> countries = repository.findCountries();

        assertEquals(List.of(new Country("US", "United States")), countries);
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(
                sqlCaptor.capture(), ArgumentMatchers.<RowMapper<Country>>any());
        assertEquals("""
                SELECT country_code, country_name
                FROM dms.app_country ac
                """.strip(), sqlCaptor.getValue().strip());
    }
}
