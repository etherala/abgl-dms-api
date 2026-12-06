package com.abgl.dms.reports;

import com.abgl.dms.metadata.MetadataDropListService;
import com.abgl.dms.repository.ReportRepository;
import com.abgl.dms.repository.ReportRepository.AuthorizedReport;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportServiceTest {

    private final ReportRepository repository = mock(ReportRepository.class);
    private final ReportService service = new ReportService(
            repository,
            mock(MetadataDropListService.class),
            mock(NamedParameterJdbcTemplate.class),
            mock(DataSource.class),
            Path.of(".").toAbsolutePath().toString(),
            List.of("/api/entities"),
            100,
            1024,
            20,
            60_000);

    @Test
    void onlyReturnsReportForAnAuthorizedUser() {
        when(repository.findAuthorizedReport("alice", "RPT01")).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () -> service.getReport("alice", "RPT01"));
    }

    @Test
    void exposesApiLovEndpointOnlyWhenItIsAllowListed() {
        when(repository.findAuthorizedReport("alice", "RPT01"))
                .thenReturn(Optional.of(authorizedReport()));
        when(repository.findParameters("RPT01")).thenReturn(List.of(parameter(
                "REFERENCE", "API", "/api/entities?search=<query>&limit=50")));

        ReportDefinition definition = service.getReport("alice", "RPT01");

        assertEquals("/api/entities?search=<query>&limit=50",
                definition.parameters().getFirst().apiServiceEndpoint());
    }

    @Test
    void rejectsConfiguredExternalApiLovEndpoints() {
        when(repository.findAuthorizedReport("alice", "RPT01"))
                .thenReturn(Optional.of(authorizedReport()));
        when(repository.findParameters("RPT01")).thenReturn(List.of(parameter(
                "REFERENCE", "API", "https://example.invalid/lookup")));

        assertThrows(IllegalStateException.class, () -> service.getReport("alice", "RPT01"));
    }

    @Test
    void rejectsUnsupportedFormatBeforeLoadingTemplate() {
        when(repository.findAuthorizedReport("alice", "RPT01"))
                .thenReturn(Optional.of(authorizedReport()));

        ReportGenerationRequest request = new ReportGenerationRequest("XLSX", Map.of());
        assertThrows(IllegalArgumentException.class, () -> service.generate("alice", "RPT01", request));
    }

    @Test
    void enforcesMandatoryAndTypedNumericParameterBounds() {
        when(repository.findAuthorizedReport("alice", "RPT01"))
                .thenReturn(Optional.of(authorizedReport()));
        when(repository.findParameters("RPT01")).thenReturn(List.of(
                new ReportParameter("COUNT", "Count", "P_COUNT", "INTEGER", "NUMBER",
                        true, null, null, null, null, null, 1, true, true, false,
                        null, "1", "10", null, null)));

        assertThrows(IllegalArgumentException.class, () -> service.generate(
                "alice", "RPT01", new ReportGenerationRequest("PDF", Map.of())));
        assertThrows(IllegalArgumentException.class, () -> service.generate(
                "alice", "RPT01", new ReportGenerationRequest("PDF", Map.of("COUNT", 0))));
    }

    @Test
    void rejectsTemplatePathTraversalBeforeReadingAnyFile() {
        when(repository.findAuthorizedReport("alice", "RPT01"))
                .thenReturn(Optional.of(new AuthorizedReport(
                        new ReportSummary("RPT01", "Inventory", null, true, false, "PDF", List.of("PDF")),
                        "inventory.jasper", "/../../outside/")));
        when(repository.findParameters("RPT01")).thenReturn(List.of());

        assertThrows(IllegalStateException.class, () -> service.generate(
                "alice", "RPT01", new ReportGenerationRequest("PDF", Map.of())));
    }

    private static AuthorizedReport authorizedReport() {
        ReportSummary summary = new ReportSummary(
                "RPT01", "Inventory", null, true, false, "PDF", List.of("PDF"));
        return new AuthorizedReport(summary, "inventory.jasper", "/reports/");
    }

    private static ReportParameter parameter(String code, String source, String endpoint) {
        return new ReportParameter(code, code, "P_" + code, "STRING", "DROPDOWN",
                false, null, source, null, null, null, 1, true, true, false,
                null, null, null, null, endpoint);
    }
}
