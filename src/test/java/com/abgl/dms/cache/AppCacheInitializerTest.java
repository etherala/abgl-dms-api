package com.abgl.dms.cache;

import com.abgl.dms.country.Country;
import com.abgl.dms.repository.AppMetadataRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AppCacheInitializerTest {

    @Test
    void runCachesMetadataAndCountries() {
        AppCache appCache = new AppCache();
        AppMetadataRepository repository = mock(AppMetadataRepository.class);
        Map<String, Map<String, String>> metadata = Map.of("type", Map.of("code", "description"));
        List<Country> countries = List.of(new Country("US", "United States"));
        when(repository.findDropListMetadata()).thenReturn(metadata);
        when(repository.findCountries()).thenReturn(countries);
        AppCacheInitializer initializer = new AppCacheInitializer(appCache, repository);

        initializer.run(new DefaultApplicationArguments());

        assertEquals(metadata, appCache.get(
                AppCacheInitializer.METADATA_DROPLIST, MetadataDropList.class).valuesByType());
        assertEquals(countries, appCache.get(
                AppCacheInitializer.COUNTRIES, CountryList.class).countries());
    }
}
