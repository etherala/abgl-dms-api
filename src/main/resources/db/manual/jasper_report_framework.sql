CREATE TABLE IF NOT EXISTS dms.app_report_master
(
    report_id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    report_code         VARCHAR(30) NOT NULL UNIQUE,
    report_name         VARCHAR(150) NOT NULL UNIQUE,
    report_description  VARCHAR(500),
    report_group        VARCHAR(100) NOT NULL,
    jasper_file_name    VARCHAR(200) NOT NULL,
    jasper_file_path    VARCHAR(500) NOT NULL,
    report_type         VARCHAR(20) NOT NULL DEFAULT 'JASPER'
                        CHECK (report_type = 'JASPER'),
    allow_pdf           BOOLEAN NOT NULL DEFAULT TRUE,
    allow_excel         BOOLEAN NOT NULL DEFAULT TRUE,
    default_format      VARCHAR(10) NOT NULL DEFAULT 'PDF'
                        CHECK (default_format IN ('PDF', 'XLSX')),
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    display_order       INTEGER NOT NULL DEFAULT 0,
    created_by          VARCHAR(150),
    created_datetime    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(150),
    updated_datetime    TIMESTAMPTZ,
    CONSTRAINT chk_app_report_master_default_format
        CHECK ((default_format <> 'PDF' OR allow_pdf)
           AND (default_format <> 'XLSX' OR allow_excel)),
    CONSTRAINT chk_app_report_master_at_least_one_format
        CHECK (allow_pdf OR allow_excel)
);

CREATE TABLE IF NOT EXISTS dms.app_report_parameter
(
    parameter_id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    report_code            VARCHAR(30) NOT NULL
                           REFERENCES dms.app_report_master(report_code) ON DELETE CASCADE,
    parameter_code         VARCHAR(50) NOT NULL,
    parameter_name         VARCHAR(100) NOT NULL,
    jasper_parameter_name  VARCHAR(100) NOT NULL,
    data_type              VARCHAR(30) NOT NULL
                           CHECK (data_type IN ('STRING', 'INTEGER', 'LONG', 'DECIMAL',
                                                'DATE', 'DATETIME', 'BOOLEAN')),
    component_type         VARCHAR(30) NOT NULL
                           CHECK (component_type IN ('TEXT', 'NUMBER', 'DATE', 'DATETIME',
                               'DROPDOWN', 'MULTISELECT', 'CHECKBOX', 'RADIO', 'HIDDEN',
                               'SEARCHABLE_DROPDOWN', 'DYNAMIC_SEARCH_DROPDOWN')),
    is_mandatory           BOOLEAN NOT NULL DEFAULT FALSE,
    default_value          VARCHAR(500),
    lov_source_type        VARCHAR(20)
                           CHECK (lov_source_type IS NULL OR lov_source_type IN ('STATIC', 'QUERY', 'API')),
    lov_source_code        VARCHAR(100),
    placeholder            VARCHAR(150),
    help_text              VARCHAR(300),
    display_order          INTEGER NOT NULL DEFAULT 0,
    is_visible             BOOLEAN NOT NULL DEFAULT TRUE,
    is_enabled             BOOLEAN NOT NULL DEFAULT TRUE,
    allow_multiple         BOOLEAN NOT NULL DEFAULT FALSE,
    validation_expression  VARCHAR(500),
    min_value              VARCHAR(100),
    max_value              VARCHAR(100),
    depends_on_parameter   VARCHAR(50),
    is_active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_by             VARCHAR(150),
    created_datetime       TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    query_string           TEXT,
    api_service_endpoint   VARCHAR(500),
    CONSTRAINT uk_app_report_parameter UNIQUE (report_code, parameter_code),
    CONSTRAINT chk_app_report_parameter_lov_configuration CHECK (
        (lov_source_type <> 'QUERY' OR query_string IS NOT NULL)
        AND (lov_source_type <> 'API' OR api_service_endpoint IS NOT NULL)
        AND (lov_source_type <> 'STATIC' OR lov_source_code IS NOT NULL)
    )
);

CREATE INDEX IF NOT EXISTS ix_app_report_master_group_active
    ON dms.app_report_master (report_group, is_active, display_order);
CREATE INDEX IF NOT EXISTS ix_app_user_rpt_group_user_active
    ON dms.app_user_rpt_group_mst (user_id, report_group_id)
    WHERE is_active = TRUE;
CREATE INDEX IF NOT EXISTS ix_app_report_parameter_order
    ON dms.app_report_parameter (report_code, is_active, display_order);

-- report_group is the same code stored in app_user_rpt_group_mst.report_group_id
-- and is listed in app_metadata_droplist using md_type = 'REPORT_GROUPS'.
-- Use relative template paths such as '/reports/dms/document/' beneath app.reports.root-path.
