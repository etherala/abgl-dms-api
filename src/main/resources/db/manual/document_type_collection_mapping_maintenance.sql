BEGIN;

CREATE TABLE IF NOT EXISTS dms.doc_type_collection_mapping (
    collection_id VARCHAR(30) NOT NULL,
    document_type VARCHAR(30) NOT NULL,
    is_active BOOLEAN DEFAULT TRUE NOT NULL,
    created_by VARCHAR(100) NOT NULL,
    created_datetime TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by VARCHAR(100) NULL,
    updated_datetime TIMESTAMPTZ NULL,
    approved_by VARCHAR(100) NULL,
    approved_datetime TIMESTAMPTZ NULL,
    version INT4 NULL,
    CONSTRAINT doc_type_collection_mapping_pkey PRIMARY KEY (collection_id, document_type)
);

CREATE TABLE IF NOT EXISTS dms.doc_type_collection_mapping_wb (
    collection_id VARCHAR(30) NOT NULL,
    document_type VARCHAR(30) NOT NULL,
    is_active BOOLEAN DEFAULT TRUE NOT NULL,
    created_by VARCHAR(100) NOT NULL,
    created_datetime TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by VARCHAR(100) NULL,
    updated_datetime TIMESTAMPTZ NULL,
    approved_by VARCHAR(100) NULL,
    approved_datetime TIMESTAMPTZ NULL,
    version INT4 DEFAULT 1 NOT NULL,
    status VARCHAR(1) DEFAULT 'I' NOT NULL,
    submitted_by VARCHAR(100) NULL,
    submitted_datetime TIMESTAMPTZ NULL,
    rejected_by VARCHAR(100) NULL,
    rejected_datetime TIMESTAMPTZ NULL,
    rejection_remarks TEXT NULL,
    CONSTRAINT doc_type_collection_mapping_wb_pkey PRIMARY KEY (collection_id, document_type),
    CONSTRAINT doc_type_collection_mapping_wb_version_check CHECK (version > 0)
);

ALTER TABLE dms.doc_type_collection_mapping_wb
    DROP CONSTRAINT IF EXISTS doc_type_collection_mapping_wb_status_check;
ALTER TABLE dms.doc_type_collection_mapping_wb
    ADD CONSTRAINT doc_type_collection_mapping_wb_status_check CHECK (status IN ('I', 'P', 'R'));

CREATE TABLE IF NOT EXISTS dms.doc_type_collection_mapping_au (
    collection_id VARCHAR(30) NOT NULL,
    document_type VARCHAR(30) NOT NULL,
    is_active BOOLEAN NOT NULL,
    created_by VARCHAR(100) NOT NULL,
    created_datetime TIMESTAMPTZ NOT NULL,
    updated_by VARCHAR(100) NULL,
    updated_datetime TIMESTAMPTZ NULL,
    approved_by VARCHAR(100) NULL,
    approved_datetime TIMESTAMPTZ NULL,
    version INT4 NOT NULL,
    archived_by VARCHAR(100) NOT NULL,
    archived_datetime TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT doc_type_collection_mapping_au_pkey PRIMARY KEY (collection_id, document_type, version),
    CONSTRAINT doc_type_collection_mapping_au_version_check CHECK (version > 0)
);

CREATE INDEX IF NOT EXISTS idx_doc_type_collection_mapping_wb_status
    ON dms.doc_type_collection_mapping_wb (status);
CREATE INDEX IF NOT EXISTS idx_doc_type_collection_mapping_wb_document_type
    ON dms.doc_type_collection_mapping_wb (document_type);
CREATE INDEX IF NOT EXISTS idx_doc_type_collection_mapping_au_document_type
    ON dms.doc_type_collection_mapping_au (document_type);
CREATE INDEX IF NOT EXISTS idx_doc_type_collection_mapping_au_archived_datetime
    ON dms.doc_type_collection_mapping_au (archived_datetime DESC);

COMMIT;
