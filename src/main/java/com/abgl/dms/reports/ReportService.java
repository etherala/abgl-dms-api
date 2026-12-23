package com.abgl.dms.reports;

import com.abgl.dms.metadata.MetadataDropListItem;
import com.abgl.dms.metadata.MetadataDropListService;
import com.abgl.dms.repository.ReportRepository;
import com.abgl.dms.repository.ReportRepository.AuthorizedReport;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.util.JRLoader;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Date;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class ReportService {

    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]{1,50}");
    private static final Logger log = LoggerFactory.getLogger(ReportService.class);

    private final ReportRepository repository;
    private final MetadataDropListService metadataDropListService;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final DataSource dataSource;
    private final Path reportRoot;
    private final Set<String> allowedApiEndpoints;
    private final int maxLovOptions;
    private final int maxOutputBytes;
    private final int maxParameters;
    private final int queryTimeoutMillis;

    public ReportService(
            ReportRepository repository,
            MetadataDropListService metadataDropListService,
            NamedParameterJdbcTemplate namedParameterJdbcTemplate,
            DataSource dataSource,
            @Value("${app.reports.root-path:./reports}") String reportRoot,
            @Value("${app.reports.lov.allowed-endpoints:/api/entities}") List<String> allowedApiEndpoints,
            @Value("${app.reports.max-lov-options:1000}") int maxLovOptions,
            @Value("${app.reports.max-output-bytes:52428800}") int maxOutputBytes,
            @Value("${app.reports.max-parameters:100}") int maxParameters,
            @Value("${app.reports.query-timeout-ms:60000}") int queryTimeoutMillis) {
        this.repository = repository;
        this.metadataDropListService = metadataDropListService;
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
        this.dataSource = dataSource;
        this.reportRoot = Path.of(reportRoot).toAbsolutePath().normalize();
        this.allowedApiEndpoints = allowedApiEndpoints.stream()
                .map(String::trim).filter(value -> !value.isEmpty()).collect(java.util.stream.Collectors.toUnmodifiableSet());
        if (maxLovOptions < 1 || maxLovOptions > 10_000) {
            throw new IllegalArgumentException("Report LOV limit must be between 1 and 10000");
        }
        if (maxOutputBytes < 1024 || maxOutputBytes > 104_857_600) {
            throw new IllegalArgumentException("Report output limit must be between 1024 and 104857600 bytes");
        }
        if (maxParameters < 1 || maxParameters > 200) {
            throw new IllegalArgumentException("Report parameter limit must be between 1 and 200");
        }
        this.maxLovOptions = maxLovOptions;
        this.maxOutputBytes = maxOutputBytes;
        this.maxParameters = maxParameters;
        if (queryTimeoutMillis < 1000 || queryTimeoutMillis > 600_000) {
            throw new IllegalArgumentException("Report query timeout must be between 1000 and 600000 milliseconds");
        }
        this.queryTimeoutMillis = queryTimeoutMillis;
    }

    @Transactional(readOnly = true)
    public List<ReportSummary> listReports(String username) {
        return repository.findAuthorizedReports(username);
    }

    @Transactional(readOnly = true)
    public ReportDefinition getReport(String username, String reportCode) {
        AuthorizedReport authorized = requireAuthorizedReport(username, reportCode);
        List<ReportParameter> parameters = repository.findParameters(reportCode);
        validateParameterDependencies(parameters);
        if (parameters.size() > maxParameters) {
            throw new IllegalStateException("Configured report has too many parameters");
        }
        List<ReportParameter> safeParameters = parameters.stream()
                .map(parameter -> withValidatedApiEndpoint(parameter))
                .toList();
        return new ReportDefinition(authorized.summary(), safeParameters);
    }

    @Transactional(readOnly = true)
    public List<ReportLovItem> getLov(
            String username, String reportCode, String parameterCode, Map<String, Object> inputValues) {
        requireAuthorizedReport(username, reportCode);
        List<ReportParameter> reportParameters = repository.findParameters(reportCode);
        validateParameterDependencies(reportParameters);
        ReportParameter parameter = requireParameter(reportParameters, parameterCode);
        if (!parameter.enabled() || parameter.lovSourceType() == null) {
            throw new IllegalArgumentException("This report parameter does not have an active list of values");
        }
        setLocalQueryTimeout();
        return switch (parameter.lovSourceType().toUpperCase(Locale.ROOT)) {
            case "STATIC" -> staticLov(parameter);
            case "QUERY" -> queryLov(parameter, reportParameters, inputValues, reportCode, username);
            case "API" -> throw new IllegalArgumentException(
                    "API-sourced report values are retrieved from the configured allow-listed endpoint");
            default -> throw new IllegalStateException("Unsupported configured report LOV source");
        };
    }

    private List<ReportLovItem> staticLov(ReportParameter parameter) {
        List<ReportLovItem> options = metadataDropListService.getValues(requiredLovCode(parameter)).stream()
                .map(item -> new ReportLovItem(item.code(), item.description()))
                .toList();
        if (options.size() > maxLovOptions) {
            throw new IllegalStateException("Configured report metadata LOV has too many options");
        }
        return options;
    }

    @Transactional(readOnly = true)
    public GeneratedReport generate(
            String username, String reportCode, ReportGenerationRequest request) {
        AuthorizedReport report = requireAuthorizedReport(username, reportCode);
        String format = request.format().trim().toUpperCase(Locale.ROOT);
        if (("PDF".equals(format) && !report.summary().allowPdf())
                || ("XLSX".equals(format) && !report.summary().allowExcel())) {
            throw new IllegalArgumentException("The requested output format is not enabled for this report");
        }

        List<ReportParameter> parameters = repository.findParameters(reportCode);
        if (parameters.size() > maxParameters) {
            throw new IllegalStateException("Configured report has too many parameters");
        }
        Map<String, Object> valuesByCode = validateParameters(parameters, request.parameters(), username);
        validateOptionSelections(parameters, valuesByCode, request.parameters(), reportCode, username);
        Map<String, Object> jasperParameters = new HashMap<>();
        for (ReportParameter parameter : parameters) {
            if (parameter.enabled() && parameter.visible() || "HIDDEN".equalsIgnoreCase(parameter.componentType())) {
                if (valuesByCode.containsKey(parameter.parameterCode())) {
                    jasperParameters.put(parameter.jasperParameterName(),
                            valuesByCode.get(parameter.parameterCode()));
                }
            }
        }

        Path jasperFile = resolveTemplate(report.jasperFilePath(), report.jasperFileName());
        try {
            JasperReport template = (JasperReport) JRLoader.loadObject(jasperFile.toFile());
            setLocalQueryTimeout();
            Connection connection = DataSourceUtils.getConnection(dataSource);
            try {
                JasperPrint print = JasperFillManager.fillReport(template, jasperParameters, connection);
                LimitedByteArrayOutputStream output = new LimitedByteArrayOutputStream(maxOutputBytes);
                if ("PDF".equals(format)) {
                    JasperExportManager.exportReportToPdfStream(print, output);
                } else {
                    JRXlsxExporter exporter = new JRXlsxExporter();
                    exporter.setExporterInput(new SimpleExporterInput(print));
                    exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(output));
                    exporter.exportReport();
                }
                String extension = "PDF".equals(format) ? "pdf" : "xlsx";
                return new GeneratedReport(
                        output.toByteArray(),
                        "PDF".equals(format)
                                ? "application/pdf"
                                : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        safeFileName(report.summary().reportCode()) + "." + extension);
            } finally {
                DataSourceUtils.releaseConnection(connection, dataSource);
            }
        } catch (JRException exception) {
            throw new IllegalStateException("Jasper report generation failed", exception);
        }
    }

    private List<ReportLovItem> queryLov(
            ReportParameter parameter,
            List<ReportParameter> reportParameters,
            Map<String, Object> inputValues,
            String reportCode,
            String username) {
        String sql = ReportSqlValidator.requireReadOnlySelect(repository
                .findLovQuery(reportCode, parameter.parameterCode())
                .orElseThrow(() -> new IllegalStateException("Configured report LOV query is missing")));
        if (reportParameters.size() > maxParameters) {
            throw new IllegalStateException("Configured report has too many parameters");
        }
        Map<String, Object> values = validateParameters(reportParameters, inputValues, username, false);
        MapSqlParameterSource sqlParameters = new MapSqlParameterSource();
        for (ReportParameter definition : reportParameters) {
            if (values.containsKey(definition.parameterCode())) {
                sqlParameters.addValue(definition.parameterCode(), values.get(definition.parameterCode()));
            } else {
                sqlParameters.addValue(definition.parameterCode(), null, sqlType(definition.dataType()));
            }
        }
        setLocalQueryTimeout();
        String executedSql = "SELECT code, value FROM (" + sql + ") report_lov LIMIT " + (maxLovOptions + 1);
        log.debug("Executing report LOV query: reportCode={}, parameterCode={}, sql={}, parameters={}",
                reportCode, parameter.parameterCode(), executedSql, sqlParameters.getValues());
        List<ReportLovItem> options = namedParameterJdbcTemplate.query(
                executedSql,
                sqlParameters, (rs, rowNum) -> {
                    String code = rs.getString("code");
                    String value = rs.getString("value");
                    if (code == null || value == null) {
                        throw new IllegalStateException("Configured report LOV query returned null code or value");
                    }
                    return new ReportLovItem(code, value);
                });
        log.debug("Report LOV query completed: reportCode={}, parameterCode={}, optionCount={}",
                reportCode, parameter.parameterCode(), options.size());
        if (options.size() > maxLovOptions) {
            throw new IllegalStateException("Configured report LOV query returned too many options");
        }
        return options;
    }

    private Map<String, Object> validateParameters(
            List<ReportParameter> definitions, Map<String, Object> submitted, String username) {
        return validateParameters(definitions, submitted, username, true);
    }

    private Map<String, Object> validateParameters(
            List<ReportParameter> definitions,
            Map<String, Object> submitted,
            String username,
            boolean validateMandatory) {
        Set<String> known = definitions.stream().map(ReportParameter::parameterCode)
                .collect(java.util.stream.Collectors.toSet());
        for (String key : submitted.keySet()) {
            if (!known.contains(key)) {
                throw new IllegalArgumentException("Unknown report parameter: " + key);
            }
        }
        Map<String, Object> converted = new LinkedHashMap<>();
        for (ReportParameter definition : definitions) {
            if (!definition.enabled() && !"HIDDEN".equalsIgnoreCase(definition.componentType())) continue;
            Object value = submitted.get(definition.parameterCode());
            if ("HIDDEN".equalsIgnoreCase(definition.componentType())) {
                value = "USERNAME".equalsIgnoreCase(definition.parameterCode())
                        ? username : definition.defaultValue();
            } else if (isEmpty(value) && definition.defaultValue() != null
                    && !definition.defaultValue().isBlank()) {
                value = definition.defaultValue();
            }
            if (isEmpty(value)) {
                if (validateMandatory && definition.mandatory()) {
                    throw new IllegalArgumentException(definition.parameterName() + " is required");
                }
                continue;
            }
            Object typedValue = convertValue(definition, value);
            validateBounds(definition, typedValue);
            converted.put(definition.parameterCode(), typedValue);
        }
        return converted;
    }

    private void validateOptionSelections(
            List<ReportParameter> definitions,
            Map<String, Object> valuesByCode,
            Map<String, Object> submitted,
            String reportCode,
            String username) {
        for (ReportParameter parameter : definitions) {
            Object selected = valuesByCode.get(parameter.parameterCode());
            log.debug("Validating report parameter selection: reportCode={}, parameterCode={}, selected={} , lovSourceType={}", reportCode, parameter.parameterCode(), selected, parameter.lovSourceType());
            if (selected == null || parameter.lovSourceType() == null) continue;
            List<String> allowed = switch (parameter.lovSourceType().toUpperCase(Locale.ROOT)) {
                case "STATIC" -> metadataDropListService.getValues(requiredLovCode(parameter)).stream()
                        .map(MetadataDropListItem::code).toList();
                case "QUERY" -> queryLov(parameter, definitions, submitted, reportCode, username).stream()
                        .map(ReportLovItem::code).toList();
                default -> List.of();
            };
            if ("STATIC".equalsIgnoreCase(parameter.lovSourceType())
                    || "QUERY".equalsIgnoreCase(parameter.lovSourceType())) {
                List<?> selectedValues = selected instanceof List<?> list ? list : List.of(selected);
                if (selectedValues.stream().map(Objects::toString).anyMatch(code -> !allowed.contains(code))) {
                    throw new IllegalArgumentException(parameter.parameterName() + " contains an invalid selection");
                }
            }
        }
    }

    private void setLocalQueryTimeout() {
        namedParameterJdbcTemplate.getJdbcTemplate().execute(
                "SET LOCAL statement_timeout = '" + queryTimeoutMillis + "ms'");
    }

    private Object convertValue(ReportParameter definition, Object value) {
        if (definition.allowMultiple()) {
            if (!(value instanceof List<?> list)) {
                throw new IllegalArgumentException(definition.parameterName() + " must be a list of values");
            }
            if (list.size() > maxLovOptions) {
                throw new IllegalArgumentException(definition.parameterName() + " has too many selected values");
            }
            return list.stream().map(item -> convertScalar(definition, item)).toList();
        }
        if (value instanceof List<?>) {
            throw new IllegalArgumentException(definition.parameterName() + " accepts only one value");
        }
        return convertScalar(definition, value);
    }

    private Object convertScalar(ReportParameter definition, Object value) {
        if (!(value instanceof String || value instanceof Number || value instanceof Boolean)) {
            throw new IllegalArgumentException(definition.parameterName() + " has an invalid value");
        }
        String text = Objects.toString(value, "");
        try {
            return switch (definition.dataType().toUpperCase(Locale.ROOT)) {
                case "STRING" -> {
                    if (text.length() > 4000) throw new IllegalArgumentException(
                            definition.parameterName() + " exceeds the maximum length");
                    if (definition.validationExpression() != null
                            && !Pattern.compile(definition.validationExpression()).matcher(text).matches()) {
                        throw new IllegalArgumentException(definition.parameterName() + " has an invalid value");
                    }
                    yield text;
                }
                case "INTEGER" -> Integer.valueOf(text);
                case "LONG" -> Long.valueOf(text);
                case "DECIMAL" -> new BigDecimal(text);
                case "DATE" -> Date.valueOf(LocalDate.parse(text));
                case "DATETIME" -> Timestamp.valueOf(parseDateTime(text));
                case "BOOLEAN" -> {
                    if (!"true".equalsIgnoreCase(text) && !"false".equalsIgnoreCase(text)) {
                        throw new IllegalArgumentException(definition.parameterName() + " must be true or false");
                    }
                    yield Boolean.valueOf(text);
                }
                default -> throw new IllegalStateException("Unsupported report parameter data type");
            };
        } catch (NumberFormatException | DateTimeParseException exception) {
            throw new IllegalArgumentException(definition.parameterName() + " has an invalid value", exception);
        }
    }

    private void validateBounds(ReportParameter definition, Object value) {
        if (value instanceof List<?> list) {
            list.forEach(item -> validateBounds(definition, item));
            return;
        }
        String type = definition.dataType().toUpperCase(Locale.ROOT);
        if (definition.minValue() == null && definition.maxValue() == null) return;
        if (value instanceof Number number) {
            BigDecimal actual = new BigDecimal(number.toString());
            checkNumericBound(actual, definition.minValue(), true, definition.parameterName());
            checkNumericBound(actual, definition.maxValue(), false, definition.parameterName());
        } else if (value instanceof Date date) {
            LocalDate actual = date.toLocalDate();
            checkDateBound(actual, definition.minValue(), true, definition.parameterName());
            checkDateBound(actual, definition.maxValue(), false, definition.parameterName());
        } else if (value instanceof Timestamp timestamp) {
            LocalDateTime actual = timestamp.toLocalDateTime();
            checkDateTimeBound(actual, definition.minValue(), true, definition.parameterName());
            checkDateTimeBound(actual, definition.maxValue(), false, definition.parameterName());
        } else if ("STRING".equals(type)) {
            int length = value.toString().length();
            checkNumericBound(BigDecimal.valueOf(length), definition.minValue(), true, definition.parameterName());
            checkNumericBound(BigDecimal.valueOf(length), definition.maxValue(), false, definition.parameterName());
        }
    }

    private static void checkNumericBound(BigDecimal actual, String configured, boolean minimum, String name) {
        if (configured == null) return;
        BigDecimal bound = new BigDecimal(configured);
        if ((minimum && actual.compareTo(bound) < 0) || (!minimum && actual.compareTo(bound) > 0)) {
            throw new IllegalArgumentException(name + (minimum ? " is below its minimum" : " exceeds its maximum"));
        }
    }

    private static void checkDateBound(LocalDate actual, String configured, boolean minimum, String name) {
        if (configured == null) return;
        LocalDate bound = LocalDate.parse(configured);
        if ((minimum && actual.isBefore(bound)) || (!minimum && actual.isAfter(bound))) {
            throw new IllegalArgumentException(name + (minimum ? " is before its minimum date" : " is after its maximum date"));
        }
    }

    private static void checkDateTimeBound(
            LocalDateTime actual, String configured, boolean minimum, String name) {
        if (configured == null) return;
        LocalDateTime bound = parseDateTime(configured);
        if ((minimum && actual.isBefore(bound)) || (!minimum && actual.isAfter(bound))) {
            throw new IllegalArgumentException(name + (minimum ? " is before its minimum date/time" : " is after its maximum date/time"));
        }
    }

    private ReportParameter requireParameter(String reportCode, String parameterCode) {
        return requireParameter(repository.findParameters(reportCode), parameterCode);
    }

    private static ReportParameter requireParameter(List<ReportParameter> parameters, String parameterCode) {
        return parameters.stream()
                .filter(parameter -> parameter.parameterCode().equals(parameterCode) && parameter.visible())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Report parameter was not found"));
    }

    private static void validateParameterDependencies(List<ReportParameter> parameters) {
        Map<String, ReportParameter> byCode = parameters.stream()
                .collect(java.util.stream.Collectors.toMap(ReportParameter::parameterCode, parameter -> parameter));
        for (ReportParameter parameter : parameters) {
            String dependency = parameter.dependsOnParameter();
            if (dependency == null || dependency.isBlank()) continue;
            if (parameter.parameterCode().equals(dependency)
                    || !byCode.containsKey(dependency)
                    || !"QUERY".equalsIgnoreCase(parameter.lovSourceType())) {
                throw new IllegalStateException("Configured report parameter dependency is invalid");
            }
            Set<String> visited = new java.util.HashSet<>();
            String current = parameter.parameterCode();
            while (current != null) {
                if (!visited.add(current)) {
                    throw new IllegalStateException("Configured report parameter dependencies contain a cycle");
                }
                ReportParameter currentParameter = byCode.get(current);
                current = currentParameter == null ? null : currentParameter.dependsOnParameter();
            }
        }
    }

    private static int sqlType(String dataType) {
        return switch (dataType.toUpperCase(Locale.ROOT)) {
            case "STRING" -> Types.VARCHAR;
            case "INTEGER" -> Types.INTEGER;
            case "LONG" -> Types.BIGINT;
            case "DECIMAL" -> Types.NUMERIC;
            case "DATE" -> Types.DATE;
            case "DATETIME" -> Types.TIMESTAMP;
            case "BOOLEAN" -> Types.BOOLEAN;
            default -> throw new IllegalStateException("Unsupported report parameter data type");
        };
    }

    private ReportParameter withValidatedApiEndpoint(ReportParameter parameter) {
        if (!"API".equalsIgnoreCase(parameter.lovSourceType())) return parameter;
        String endpoint = validateApiEndpoint(parameter.apiServiceEndpoint());
        return new ReportParameter(
                parameter.parameterCode(), parameter.parameterName(), parameter.jasperParameterName(),
                parameter.dataType(), parameter.componentType(), parameter.mandatory(), parameter.defaultValue(),
                parameter.lovSourceType(), parameter.lovSourceCode(), parameter.placeholder(), parameter.helpText(),
                parameter.displayOrder(), parameter.visible(), parameter.enabled(), parameter.allowMultiple(),
                parameter.validationExpression(), parameter.minValue(), parameter.maxValue(),
                parameter.dependsOnParameter(), endpoint);
    }

    private String validateApiEndpoint(String configured) {
        if (configured == null || configured.length() > 500) {
            throw new IllegalStateException("Configured report API LOV endpoint is missing or too long");
        }
        URI uri;
        try {
            uri = URI.create(configured.replaceAll("(?i)<query>", "query"));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Configured report API LOV endpoint is invalid", exception);
        }
        String path = uri.getPath();
        if (uri.isAbsolute() || uri.getHost() != null || path == null || !path.startsWith("/")
                || path.startsWith("//") || path.contains("..") || !allowedApiEndpoints.contains(path)) {
            throw new IllegalStateException("Configured report API LOV endpoint is not allow-listed");
        }
        String normalizedTemplate = configured.replaceAll("(?i)<query>", "");
        if (normalizedTemplate.contains("<") || normalizedTemplate.contains(">")) {
            throw new IllegalStateException("Configured report API LOV endpoint has an unsupported placeholder");
        }
        String query = uri.getRawQuery();
        if (query != null && !query.matches("[A-Za-z0-9_=&%<>.-]{1,400}")) {
            throw new IllegalStateException("Configured report API LOV query string contains unsupported characters");
        }
        return configured;
    }

    private Path resolveTemplate(String configuredPath, String configuredFileName) {
        if (configuredFileName == null || configuredFileName.isBlank()
                || configuredFileName.contains("/") || configuredFileName.contains("\\")
                || !configuredFileName.toLowerCase(Locale.ROOT).endsWith(".jasper")) {
            throw new IllegalStateException("Configured Jasper template filename is invalid");
        }
        String relative = configuredPath == null ? "" : configuredPath.trim().replace('\\', '/');
        while (relative.startsWith("/")) relative = relative.substring(1);
        Path directory = Path.of(relative).normalize();
        if (directory.isAbsolute() || directory.startsWith("..")) {
            throw new IllegalStateException("Configured Jasper template path is outside the report root");
        }
        try {
            Path root = reportRoot.toRealPath();
            Path file = root.resolve(directory).resolve(configuredFileName).normalize();
            Path realFile = file.toRealPath();
            if (!realFile.startsWith(root) || !Files.isRegularFile(realFile)) {
                throw new IllegalStateException("Configured Jasper template is outside the report root");
            }
            return realFile;
        } catch (IOException exception) {
            throw new IllegalStateException("Configured Jasper template could not be found", exception);
        }
    }

    private AuthorizedReport requireAuthorizedReport(String username, String reportCode) {
        if (!CODE.matcher(reportCode).matches()) {
            throw new IllegalArgumentException("Report code is invalid");
        }
        return repository.findAuthorizedReport(username, reportCode)
                .orElseThrow(() -> new NoSuchElementException("Report was not found or is not authorized"));
    }

    private static String requiredLovCode(ReportParameter parameter) {
        if (parameter.lovSourceCode() == null || parameter.lovSourceCode().isBlank()) {
            throw new IllegalStateException("Static report LOV is missing its metadata type");
        }
        return parameter.lovSourceCode();
    }

    private static boolean isEmpty(Object value) {
        return value == null || value instanceof String text && text.isBlank()
                || value instanceof List<?> list && list.isEmpty();
    }

    private static LocalDateTime parseDateTime(String text) {
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ignored) {
            return OffsetDateTime.parse(text).toLocalDateTime();
        }
    }

    private static String safeFileName(String reportCode) {
        return reportCode.replaceAll("[^A-Za-z0-9_-]", "_");
    }

    public record GeneratedReport(byte[] content, String contentType, String fileName) {}

    private static final class LimitedByteArrayOutputStream extends ByteArrayOutputStream {
        private final int limit;

        private LimitedByteArrayOutputStream(int limit) {
            if (limit <= 0) throw new IllegalStateException("Report output limit must be positive");
            this.limit = limit;
        }

        @Override
        public synchronized void write(int value) {
            ensureCapacityFor(1);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] buffer, int offset, int length) {
            ensureCapacityFor(length);
            super.write(buffer, offset, length);
        }

        private void ensureCapacityFor(int length) {
            if (length < 0 || count > limit - length) {
                throw new IllegalStateException("Generated report exceeds the configured output limit");
            }
        }
    }
}
