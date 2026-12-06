# Configuration-driven Jasper reports

The report framework reads report definitions and filter metadata from PostgreSQL, resolves compiled Jasper templates beneath a configured filesystem root, and makes catalog entries available only to users assigned to the matching report group. The frontend Reports workspace renders configured parameters and downloads synchronous PDF or XLSX output.

## Database setup

Run `src/main/resources/db/manual/jasper_report_framework.sql` after the existing user/report-group mapping tables are available. The script creates only `dms.app_report_master` and `dms.app_report_parameter`; it intentionally does not create report-access or report-parameter-LOV tables.

`app_report_master.report_group` must be the same code stored in `app_user_rpt_group_mst.report_group_id` and in `app_metadata_droplist.md_code` for `md_type = 'REPORT_GROUPS'`. Ensure an active approved user mapping exists in `app_user_rpt_group_mst` before expecting a report to appear. The API derives the user ID from the authenticated session; it does not accept a username from the client.

The supplied draft schema was normalized: report code and name uniqueness are declared once, table constraints are syntactically valid, status/default columns have explicit nullability, and the report-group link uses the existing user/group mapping rather than legacy access tables.

## Template deployment and application properties

Set `app.reports.root-path` (or environment variable `DMS_REPORT_ROOT`) to a directory readable by the API process. `jasper_file_path` is a relative directory beneath this root (a leading slash is treated as a path separator, not as a filesystem root), and `jasper_file_name` must be a `.jasper` file. The API canonicalizes both paths and refuses traversal, symlink escapes, and files outside the root.

Example configuration:

```properties
app.reports.root-path=D:/dms/reports
app.reports.max-parameters=100
app.reports.max-lov-options=1000
app.reports.max-output-bytes=52428800
app.reports.query-timeout-ms=60000
app.reports.lov.allowed-endpoints=/api/entities
```

Deploy compiled templates under the configured root, for example `D:/dms/reports/reports/dms/document/Inventory.jasper` when the database path is `/reports/dms/document/`. Compile or recompile templates with JasperReports 7.x Studio to match the JasperReports 7.1.1 runtime; JasperReports 7 changed serialized report/template formats, so previously compiled templates must be regenerated for this runtime. Report templates must use the runtime connection and query only data the API database account is authorized to read. Prefer a database account with read-only grants for report execution.

## Configuration examples

```sql
INSERT INTO dms.app_report_master
    (report_code, report_name, report_description, report_group,
     jasper_file_name, jasper_file_path, allow_pdf, allow_excel,
     default_format, display_order, created_by)
VALUES
    ('RPT01', 'Document Inventory', 'Authorized document inventory',
     'GENERAL_RPTS', 'Inventory.jasper', '/reports/dms/document/',
     TRUE, TRUE, 'PDF', 1, 'admin');

INSERT INTO dms.app_report_parameter
    (report_code, parameter_code, parameter_name, jasper_parameter_name,
     data_type, component_type, is_mandatory, lov_source_type,
     lov_source_code, display_order, is_visible, is_enabled, is_active, created_by)
VALUES
    ('RPT01', 'USERNAME', 'Username', 'P_USERNAME',
     'STRING', 'HIDDEN', TRUE, NULL, NULL, 1, FALSE, TRUE, TRUE, 'admin'),
    ('RPT01', 'COLLECTION', 'Collection', 'P_COLLECTION',
     'STRING', 'DROPDOWN', FALSE, 'STATIC', 'DOC_COLLECTION', 2, TRUE, TRUE, TRUE, 'admin');
```

The server always supplies the authenticated username for a hidden parameter whose `parameter_code` is `USERNAME`; it ignores any client-supplied value. For other hidden parameters, configure `default_value`.

Static LOVs use the metadata cache by `lov_source_code` (`md_type`) and emit metadata code/description pairs. Query LOV SQL must return columns named `code` and `value`:

```sql
UPDATE dms.app_report_parameter
SET lov_source_type = 'QUERY',
    query_string = 'SELECT md_code AS code, md_desc AS value
                    FROM dms.app_metadata_droplist
                    WHERE md_type = ''DOC_COLLECTION''
                      AND status = ''A''
                      AND is_active = TRUE
                    ORDER BY md_desc'
WHERE report_code = 'RPT01' AND parameter_code = 'COLLECTION';
```

Configured LOV SQL is restricted to a single `SELECT`/`WITH` statement, run in a read-only transaction with named parameters bound from report parameter codes (for example `:COLLECTION`), capped at `max-lov-options`, and subject to the PostgreSQL `statement_timeout`. Do not concatenate request values into SQL. Restrict who can modify report configuration and use database-level read-only grants for any tables/views exposed to reports.

API LOVs are invoked by the browser as same-origin GET requests. Their path must exactly match an entry in `app.reports.lov.allowed-endpoints`; external hosts, absolute URLs, and path traversal are rejected. The only supported endpoint placeholder is `<query>`, replaced with a URL-encoded search term. API responses may be an array or `{ "items": [...] }`; option keys are `code`/`value` (also `md_code`/`md_desc` and `entityCode`/`entityName` are recognized).

## API

All endpoints require an authenticated session and report-group authorization:

| Method and path | Purpose |
|---|---|
| `GET /api/reports` | Return the caller's active reports |
| `GET /api/reports/{reportCode}` | Return report details and active visible parameter definitions |
| `POST /api/reports/{reportCode}/parameters/{parameterCode}/lov` | Resolve a STATIC or QUERY LOV; body: `{"parameters":{"COLLECTION":"..."}}` |
| `POST /api/reports/{reportCode}/generate` | Generate a file; body: `{"format":"PDF","parameters":{"COLLECTION":"..."}}` |

Generation accepts only configured PDF/XLSX formats and validates parameter type, mandatory status, length/range, regex, and configured static/query LOV selections on the server. Jasper templates are loaded from `.jasper` files only. Output is synchronous and capped by `app.reports.max-output-bytes`; errors are returned as non-success responses rather than empty-file fallbacks. POST requests require the application's CSRF token.

## Parameter metadata

Supported `data_type` values are `STRING`, `INTEGER`, `LONG`, `DECIMAL`, `DATE`, `DATETIME`, and `BOOLEAN`. Supported `component_type` values are `TEXT`, `NUMBER`, `DATE`, `DATETIME`, `DROPDOWN`, `MULTISELECT`, `CHECKBOX`, `RADIO`, `HIDDEN`, `SEARCHABLE_DROPDOWN`, and `DYNAMIC_SEARCH_DROPDOWN`.

`is_mandatory`, `default_value`, `validation_expression`, `min_value`, `max_value`, `is_visible`, `is_enabled`, `allow_multiple`, `depends_on_parameter`, and display/help fields drive both rendering and server validation. SQL LOV named placeholders use parameter codes, while Jasper fill values are keyed by `jasper_parameter_name`.

There is no report-administration UI in this delivery. Add or update records in the two configuration tables and deploy the compiled template beneath the configured root; no application code change or redeployment is needed for report metadata changes.
