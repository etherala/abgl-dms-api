package com.abgl.dms.controller;

import com.abgl.dms.reports.ReportService;
import com.abgl.dms.reports.ReportSummary;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportControllerTest {

    @Test
    void catalogUsesAuthenticatedIdentityAndDisablesCaching() {
        ReportService service = mock(ReportService.class);
        Authentication authentication = mock(Authentication.class);
        ReportSummary report = new ReportSummary("RPT01", "Inventory", null,
                true, false, "PDF", List.of("PDF"));
        when(authentication.getName()).thenReturn("alice");
        when(service.listReports("alice")).thenReturn(List.of(report));

        var response = new ReportController(service).listReports(authentication);

        assertEquals(Map.of("items", List.of(report)), response.getBody());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        verify(service).listReports("alice");
    }
}
