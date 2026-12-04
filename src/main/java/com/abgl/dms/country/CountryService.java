package com.abgl.dms.country;

import com.abgl.dms.cache.AppCache;
import com.abgl.dms.cache.AppCacheInitializer;
import com.abgl.dms.cache.CountryList;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CountryService {

    private final AppCache appCache;

    public CountryService(AppCache appCache) {
        this.appCache = appCache;
    }

    public List<Country> getCountries() {
        return appCache.get(AppCacheInitializer.COUNTRIES, CountryList.class).countries();
    }
}
