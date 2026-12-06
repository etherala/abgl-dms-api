package com.abgl.dms.reports;

import java.util.regex.Pattern;

final class ReportSqlValidator {

    private static final Pattern DANGEROUS_TOKEN = Pattern.compile(
            "(?i)\\b(insert|update|delete|merge|create|drop|alter|truncate|call|do|copy|grant|revoke|"
                    + "set|reset|lock|into|nextval|setval|pg_sleep|dblink|pg_read_file|pg_write_file|"
                    + "pg_ls_dir|pg_stat_file|pg_logdir_ls|pg_ls_logdir|set_config|set_role|"
                    + "set_session_authorization|pg_cancel_backend|pg_terminate_backend|"
                    + "lo_import|lo_export|pg_advisory_lock|pg_advisory_xact_lock)\\b");
    private static final Pattern QUERY_START = Pattern.compile("(?is)^(select\\b|with\\b)");

    private ReportSqlValidator() {}

    static String requireReadOnlySelect(String sql) {
        if (sql == null || sql.isBlank() || sql.length() > 20_000) {
            throw new IllegalStateException("Configured report LOV query is empty or too large");
        }
        String normalized = sql.trim();
        if (normalized.contains(";") || normalized.contains("--")
                || normalized.contains("/*") || normalized.contains("*/")) {
            throw new IllegalStateException("Configured report LOV query must be one comment-free statement");
        }
        if (!QUERY_START.matcher(normalized).find()) {
            throw new IllegalStateException("Configured report LOV query must be a SELECT statement");
        }
        if (DANGEROUS_TOKEN.matcher(normalized).find()) {
            throw new IllegalStateException("Configured report LOV query contains a disallowed SQL operation");
        }
        return normalized;
    }
}
