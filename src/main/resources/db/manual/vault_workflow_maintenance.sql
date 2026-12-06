BEGIN;

CREATE TABLE IF NOT EXISTS dms.vault_workflow_mst (
    workflow_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workflow_code VARCHAR(30) NOT NULL UNIQUE,
    workflow_type VARCHAR(10) NOT NULL,
    workflow_description VARCHAR(500),
    source_vault_id BIGINT,
    destination_vault_id BIGINT,
    workflow_status VARCHAR(1) DEFAULT 'D' NOT NULL,
    total_documents INT4 DEFAULT 0 NOT NULL,
    requested_by VARCHAR(100) NOT NULL,
    requested_datetime TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    submitted_by VARCHAR(100),
    submitted_datetime TIMESTAMPTZ,
    approved_by VARCHAR(100),
    approved_datetime TIMESTAMPTZ,
    rejected_by VARCHAR(100),
    rejected_datetime TIMESTAMPTZ,
    rejection_remarks TEXT,
    cancelled_by VARCHAR(100),
    cancelled_datetime TIMESTAMPTZ,
    cancellation_remarks TEXT,
    remarks TEXT,
    source_organization_code VARCHAR(30),
    destination_organization_code VARCHAR(30),
    created_by VARCHAR(100) NOT NULL,
    created_datetime TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by VARCHAR(100),
    updated_datetime TIMESTAMPTZ
);

ALTER TABLE dms.vault_workflow_mst
    ALTER COLUMN source_vault_id DROP NOT NULL,
    ALTER COLUMN destination_vault_id DROP NOT NULL;
ALTER TABLE dms.vault_workflow_mst
    DROP CONSTRAINT IF EXISTS vault_workflow_mst_type_check,
    DROP CONSTRAINT IF EXISTS vault_workflow_mst_status_check,
    DROP CONSTRAINT IF EXISTS vault_workflow_mst_documents_check;
UPDATE dms.vault_workflow_mst
   SET workflow_type = CASE workflow_type
       WHEN 'RT' THEN 'RTV'
       WHEN 'TRFV' THEN 'RTVR'
       ELSE workflow_type
   END
 WHERE workflow_type IN ('RT', 'TRFV');
ALTER TABLE dms.vault_workflow_mst
    ADD CONSTRAINT vault_workflow_mst_type_check
        CHECK (workflow_type IN ('RTV', 'RFV', 'RTVR', 'TFV', 'ITRFV', 'ETRFV')),
    ADD CONSTRAINT vault_workflow_mst_status_check
        CHECK (workflow_status IN ('D', 'P', 'A', 'R', 'X')),
    ADD CONSTRAINT vault_workflow_mst_documents_check CHECK (total_documents >= 0);

CREATE TABLE IF NOT EXISTS dms.vault_document_wb (
    vault_document_wb_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workflow_id BIGINT NOT NULL REFERENCES dms.vault_workflow_mst(workflow_id),
    image_id BIGINT NOT NULL,
    image_version INT4 NOT NULL,
    workflow_type VARCHAR(10) NOT NULL,
    action_type VARCHAR(1) DEFAULT 'I' NOT NULL,
    source_vault_id BIGINT REFERENCES dms.vault_storage_mst(vault_id),
    vault_date DATE,
    vault_recorded_by VARCHAR(100),
    destination_vault_id BIGINT REFERENCES dms.vault_storage_mst(vault_id),
    document_status VARCHAR(20) NOT NULL,
    retrieval_datetime TIMESTAMPTZ,
    expected_return_datetime TIMESTAMPTZ,
    retrieved_by VARCHAR(100),
    retrieval_purpose VARCHAR(500),
    return_datetime TIMESTAMPTZ,
    returned_by VARCHAR(100),
    return_condition VARCHAR(30),
    return_remarks TEXT,
    termination_datetime TIMESTAMPTZ,
    termination_reason VARCHAR(500),
    termination_method VARCHAR(30),
    source_organization_code VARCHAR(30),
    destination_organization_code VARCHAR(30),
    transfer_datetime TIMESTAMPTZ,
    transfer_reference VARCHAR(100),
    receiving_officer VARCHAR(100),
    received_datetime TIMESTAMPTZ,
    transfer_remarks TEXT,
    remarks TEXT,
    workflow_status VARCHAR(1) DEFAULT 'D' NOT NULL,
    created_by VARCHAR(100) NOT NULL,
    created_datetime TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by VARCHAR(100),
    updated_datetime TIMESTAMPTZ,
    approved_by VARCHAR(100),
    approved_datetime TIMESTAMPTZ,
    rejected_by VARCHAR(100),
    rejected_datetime TIMESTAMPTZ,
    rejection_remarks TEXT
);

ALTER TABLE dms.vault_document_wb
    DROP CONSTRAINT IF EXISTS vault_document_wb_type_check,
    DROP CONSTRAINT IF EXISTS vault_document_wb_status_check,
    DROP CONSTRAINT IF EXISTS vault_document_wb_action_check,
    DROP CONSTRAINT IF EXISTS vault_document_wb_document_status_check;
UPDATE dms.vault_document_wb
   SET workflow_type = CASE workflow_type
       WHEN 'RT' THEN 'RTV'
       WHEN 'TRFV' THEN 'RTVR'
       ELSE workflow_type
   END
 WHERE workflow_type IN ('RT', 'TRFV');
ALTER TABLE dms.vault_document_wb
    ADD CONSTRAINT vault_document_wb_type_check
        CHECK (workflow_type IN ('RTV', 'RFV', 'RTVR', 'TFV', 'ITRFV', 'ETRFV')),
    ADD CONSTRAINT vault_document_wb_status_check CHECK (workflow_status IN ('D', 'P', 'A', 'R', 'X')),
    ADD CONSTRAINT vault_document_wb_action_check CHECK (action_type IN ('I', 'U', 'D')),
    ADD CONSTRAINT vault_document_wb_document_status_check
        CHECK (document_status IN ('IN_VAULT', 'RETRIEVED', 'IN_TRANSFER', 'EX_TRANSFER', 'TERMINATED'));
ALTER TABLE dms.vault_document_wb
    ADD COLUMN IF NOT EXISTS vault_recorded_by VARCHAR(100);

DROP INDEX IF EXISTS dms.idx_vault_document_wb_pending;
CREATE UNIQUE INDEX IF NOT EXISTS idx_vault_document_wb_pending
    ON dms.vault_document_wb(image_id)
    WHERE workflow_status IN ('D', 'P');
CREATE INDEX IF NOT EXISTS idx_vault_document_wb_workflow
    ON dms.vault_document_wb(workflow_id, vault_document_wb_id);
CREATE INDEX IF NOT EXISTS idx_vault_workflow_status
    ON dms.vault_workflow_mst(workflow_status, requested_datetime DESC);
CREATE INDEX IF NOT EXISTS idx_vault_workflow_requested_by
    ON dms.vault_workflow_mst(requested_by, requested_datetime DESC);

CREATE TABLE IF NOT EXISTS dms.vault_document_mst (
    image_id BIGINT PRIMARY KEY,
    image_version INT4 NOT NULL,
    vault_id BIGINT REFERENCES dms.vault_storage_mst(vault_id),
    doc_vault_status VARCHAR(20) NOT NULL,
    vault_date DATE,
    vault_record_datetime TIMESTAMPTZ,
    vault_recorded_by VARCHAR(100),
    retrieval_datetime TIMESTAMPTZ,
    expected_return_datetime TIMESTAMPTZ,
    retrieved_by VARCHAR(100),
    retrieval_purpose VARCHAR(500),
    return_datetime TIMESTAMPTZ,
    returned_by VARCHAR(100),
    return_condition VARCHAR(30),
    termination_datetime TIMESTAMPTZ,
    termination_reason VARCHAR(500),
    termination_method VARCHAR(30),
    source_organization_code VARCHAR(30),
    destination_organization_code VARCHAR(30),
    transfer_datetime TIMESTAMPTZ,
    transfer_reference VARCHAR(100),
    receiving_officer VARCHAR(100),
    received_datetime TIMESTAMPTZ,
    last_workflow_id BIGINT REFERENCES dms.vault_workflow_mst(workflow_id),
    version INT4 DEFAULT 1 NOT NULL,
    is_active BOOLEAN DEFAULT TRUE NOT NULL,
    created_by VARCHAR(100) NOT NULL,
    created_datetime TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by VARCHAR(100),
    updated_datetime TIMESTAMPTZ,
    approved_by VARCHAR(100),
    approved_datetime TIMESTAMPTZ,
    vault_rec_version INT4 DEFAULT 1 NOT NULL
);

ALTER TABLE dms.vault_document_mst
    ADD COLUMN IF NOT EXISTS vault_recorded_by VARCHAR(100);
ALTER TABLE dms.vault_document_mst
    DROP CONSTRAINT IF EXISTS vault_document_mst_status_check,
    DROP CONSTRAINT IF EXISTS vault_document_mst_version_check;
ALTER TABLE dms.vault_document_mst
    ADD CONSTRAINT vault_document_mst_status_check
        CHECK (doc_vault_status IN ('IN_VAULT', 'RETRIEVED', 'IN_TRANSFER', 'TERMINATED', 'EX_TRANSFER')),
    ADD CONSTRAINT vault_document_mst_version_check CHECK (vault_rec_version > 0);

CREATE TABLE IF NOT EXISTS dms.vault_document_au (
    image_id BIGINT NOT NULL,
    image_version INT4 NOT NULL,
    vault_id BIGINT,
    doc_vault_status VARCHAR(20) NOT NULL,
    vault_date DATE,
    vault_record_datetime TIMESTAMPTZ,
    vault_recorded_by VARCHAR(100),
    retrieval_datetime TIMESTAMPTZ,
    expected_return_datetime TIMESTAMPTZ,
    retrieved_by VARCHAR(100),
    retrieval_purpose VARCHAR(500),
    return_datetime TIMESTAMPTZ,
    returned_by VARCHAR(100),
    return_condition VARCHAR(30),
    termination_datetime TIMESTAMPTZ,
    termination_reason VARCHAR(500),
    termination_method VARCHAR(30),
    source_organization_code VARCHAR(30),
    destination_organization_code VARCHAR(30),
    transfer_datetime TIMESTAMPTZ,
    transfer_reference VARCHAR(100),
    receiving_officer VARCHAR(100),
    received_datetime TIMESTAMPTZ,
    last_workflow_id BIGINT,
    is_active BOOLEAN NOT NULL,
    created_by VARCHAR(100) NOT NULL,
    created_datetime TIMESTAMPTZ NOT NULL,
    updated_by VARCHAR(100),
    updated_datetime TIMESTAMPTZ,
    approved_by VARCHAR(100),
    approved_datetime TIMESTAMPTZ,
    archived_by VARCHAR(100) NOT NULL,
    archived_datetime TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    vault_rec_version INT4 DEFAULT 1 NOT NULL,
    CONSTRAINT vault_document_au_pkey PRIMARY KEY (image_id, vault_rec_version),
    CONSTRAINT vault_document_au_version_check CHECK (vault_rec_version > 0)
);
ALTER TABLE dms.vault_document_au
    ADD COLUMN IF NOT EXISTS vault_recorded_by VARCHAR(100);

CREATE INDEX IF NOT EXISTS idx_vault_document_mst_vault
    ON dms.vault_document_mst(vault_id, doc_vault_status);
CREATE INDEX IF NOT EXISTS idx_vault_document_au_image
    ON dms.vault_document_au(image_id, archived_datetime DESC);

INSERT INTO dms.app_metadata_droplist
    (md_type, md_code, md_desc, status, is_active, created_by, created_datetime,
     approved_by, approved_datetime, version)
SELECT metadata.md_type, metadata.md_code, metadata.md_desc, 'A', TRUE, 'SYSTEM',
       CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP, 1
FROM (VALUES
    ('WFL_TYPES', 'RTV', 'Record To Vault'),
    ('WFL_TYPES', 'RFV', 'Retrieve From Vault'),
    ('WFL_TYPES', 'RTVR', 'Return To Vault'),
    ('WFL_TYPES', 'TFV', 'Termination From Vault'),
    ('WFL_TYPES', 'ITRFV', 'Internal Transfer From Vault'),
    ('WFL_TYPES', 'ETRFV', 'External Transfer From Vault')
) AS metadata(md_type, md_code, md_desc)
WHERE NOT EXISTS (
    SELECT 1 FROM dms.app_metadata_droplist existing
     WHERE existing.md_type = metadata.md_type AND existing.md_code = metadata.md_code
);

COMMIT;
