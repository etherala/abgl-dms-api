package com.abgl.dms.repository;

import com.abgl.dms.reports.ReportParameter;
import com.abgl.dms.reports.ReportSummary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
public class ReportRepository {

    private static final String AUTHORIZED_REPORTS = """
            SELECT arm.report_code, arm.report_name, arm.report_description,
                   arm.allow_pdf, arm.allow_excel, arm.default_format
            FROM dms.app_report_master arm
            WHERE arm.is_active = TRUE
              AND EXISTS (
                  SELECT 1
                  FROM dms.app_user_rpt_group_mst aurgm
                  WHERE aurgm.report_group_id = arm.report_group
                    AND aurgm.is_active = TRUE
                    AND LOWER(aurgm.user_id) = LOWER(?)
              )
            ORDER BY arm.display_order, arm.report_name, arm.report_code
            """;

    private static final String AUTHORIZED_REPORT = """
            SELECT DISTINCT arm.report_code, arm.report_name, arm.report_description,
                   arm.allow_pdf, arm.allow_excel, arm.default_format,
                   arm.jasper_file_name, arm.jasper_file_path
            FROM dms.app_report_master arm
            JOIN dms.app_user_rpt_group_mst aurgm
              ON aurgm.report_group_id = arm.report_group
             AND aurgm.is_active = TRUE
            WHERE LOWER(aurgm.user_id) = LOWER(?)
              AND arm.report_code = ?
              AND arm.is_active = TRUE
            """;

    private static final String REPORT_PARAMETERS = """
            SELECT parameter_code, parameter_name, jasper_parameter_name, data_type,
                   component_type, is_mandatory, default_value, lov_source_type,
                   lov_source_code, placeholder, help_text, display_order, is_visible,
                   is_enabled, allow_multiple, validation_expression, min_value,
                   max_value, depends_on_parameter, api_service_endpoint
            FROM dms.app_report_parameter
            WHERE report_code = ?
              AND is_active = TRUE
            ORDER BY display_order, parameter_name, parameter_code
            """;

    private final JdbcTemplate jdbcTemplate;

    public ReportRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<ReportSummary> findAuthorizedReports(String username) {
        return jdbcTemplate.query(AUTHORIZED_REPORTS, (rs, rowNum) -> mapSummary(
                rs.getString("report_code"),
                rs.getString("report_name"),
                rs.getString("report_description"),
                rs.getBoolean("allow_pdf"),
                rs.getBoolean("allow_excel"),
                rs.getString("default_format")), username);
    }

    public Optional<AuthorizedReport> findAuthorizedReport(String username, String reportCode) {
        List<AuthorizedReport> reports = jdbcTemplate.query(AUTHORIZED_REPORT, (rs, rowNum) ->
                new AuthorizedReport(
                        mapSummary(
                                rs.getString("report_code"),
                                rs.getString("report_name"),
                                rs.getString("report_description"),
                                rs.getBoolean("allow_pdf"),
                                rs.getBoolean("allow_excel"),
                                rs.getString("default_format")),
                        rs.getString("jasper_file_name"),
                        rs.getString("jasper_file_path")),
                username, reportCode);
        return reports.stream().findFirst();
    }

    public List<ReportParameter> findParameters(String reportCode) {
        return jdbcTemplate.query(REPORT_PARAMETERS, (rs, rowNum) -> new ReportParameter(
                rs.getString("parameter_code"),
                rs.getString("parameter_name"),
                rs.getString("jasper_parameter_name"),
                rs.getString("data_type"),
                rs.getString("component_type"),
                rs.getBoolean("is_mandatory"),
                rs.getString("default_value"),
                rs.getString("lov_source_type"),
                rs.getString("lov_source_code"),
                rs.getString("placeholder"),
                rs.getString("help_text"),
                rs.getInt("display_order"),
                rs.getBoolean("is_visible"),
                rs.getBoolean("is_enabled"),
                rs.getBoolean("allow_multiple"),
                rs.getString("validation_expression"),
                rs.getString("min_value"),
                rs.getString("max_value"),
                rs.getString("depends_on_parameter"),
                rs.getString("api_service_endpoint")), reportCode);
    }

    public Optional<String> findLovQuery(String reportCode, String parameterCode) {
        List<String> queries = jdbcTemplate.query(
                """
                SELECT query_string
                FROM dms.app_report_parameter
                WHERE report_code = ? AND parameter_code = ?
                  AND is_active = TRUE AND is_enabled = TRUE
                  AND lov_source_type = 'QUERY'
                """,
                (rs, rowNum) -> rs.getString("query_string"),
                reportCode, parameterCode);
        return queries.stream().filter(Objects::nonNull).findFirst();
    }

    private static ReportSummary mapSummary(
            String code, String name, String description, boolean pdf, boolean excel, String defaultFormat) {
        List<String> formats = new java.util.ArrayList<>();
        if (pdf) formats.add("PDF");
        if (excel) formats.add("XLSX");
        return new ReportSummary(code, name, description, pdf, excel, defaultFormat, List.copyOf(formats));
    }

    public record AuthorizedReport(ReportSummary summary, String jasperFileName, String jasperFilePath) {}
}
