package com.abgl.dms.controller;

import com.abgl.dms.reports.ReportDefinition;
import com.abgl.dms.reports.ReportGenerationRequest;
import com.abgl.dms.reports.ReportLovItem;
import com.abgl.dms.reports.ReportLovRequest;
import com.abgl.dms.reports.ReportService;
import com.abgl.dms.reports.ReportSummary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ContentDisposition;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/reports")
@Validated
public class ReportController {

    private static final String CODE_PATTERN = "[A-Za-z0-9_-]{1,50}";

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping
    public ResponseEntity<Map<String, List<ReportSummary>>> listReports(Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("items", reportService.listReports(authentication.getName())));
    }

    @GetMapping("/{reportCode}")
    public ResponseEntity<ReportDefinition> getReport(
            Authentication authentication,
            @PathVariable @NotBlank @Size(max = 50) @Pattern(regexp = CODE_PATTERN) String reportCode) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(reportService.getReport(authentication.getName(), reportCode));
    }

    @PostMapping("/{reportCode}/parameters/{parameterCode}/lov")
    public ResponseEntity<Map<String, List<ReportLovItem>>> getParameterLov(
            Authentication authentication,
            @PathVariable @NotBlank @Size(max = 50) @Pattern(regexp = CODE_PATTERN) String reportCode,
            @PathVariable @NotBlank @Size(max = 50) @Pattern(regexp = CODE_PATTERN) String parameterCode,
            @Valid @RequestBody ReportLovRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("items", reportService.getLov(
                        authentication.getName(), reportCode, parameterCode, request.parameters())));
    }

    @PostMapping("/{reportCode}/generate")
    public ResponseEntity<byte[]> generate(
            Authentication authentication,
            @PathVariable @NotBlank @Size(max = 50) @Pattern(regexp = CODE_PATTERN) String reportCode,
            @Valid @RequestBody ReportGenerationRequest request) {
        ReportService.GeneratedReport report = reportService.generate(
                authentication.getName(), reportCode, request);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(report.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(report.fileName(), StandardCharsets.UTF_8).build());
        headers.setContentLength(report.content().length);
        headers.setCacheControl("no-store");
        return new ResponseEntity<>(report.content(), headers, HttpStatus.OK);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleInvalidRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(NoSuchElementException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", exception.getMessage()));
    }
}
