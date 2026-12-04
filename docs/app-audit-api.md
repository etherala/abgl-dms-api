# Application audit API response

Document audit view, document-type maintenance, user maintenance record audit, metadata maintenance audit, and vault maintenance audit endpoints all read from `dms.app_audit` through the shared application audit service.

Each audit endpoint returns a bare JSON array in descending action time and audit ID order. The item shape uses camelCase fields:

```json
[
  {
    "auditId": 246,
    "actionType": "I",
    "workflowType": "DOC_UPLOAD",
    "workflowCode": "390",
    "actionBy": "admin",
    "actionAt": "2026-11-28T04:10:21.046401Z",
    "actionDescription": "Saved document draft",
    "remarks": "Document saved as Draft."
  }
]
```

The shared query is scoped by both `wflow_type` and `wflow_code`. User and vault audit views can include related workbench workflow codes; document visibility and maintenance record lookup checks remain in their respective services.

| View | Endpoint |
|---|---|
| Document audit view | `POST /api/documents/auditview` |
| Document type record audit | `GET /api/document-types/maintenance/records/{id}/audit` |
| Document type workbench audit | `GET /api/document-types/maintenance/workbench/{id}/audit` |
| User maintenance record audit | `GET /api/users/maintenance/records/{userId}/audit` |
| Metadata record audit | `GET /api/metadata/maintenance/records/{id}/audit` |
| Metadata workbench audit | `GET /api/metadata/maintenance/workbench/{wbId}/audit` |
| Vault record audit | `GET /api/vault/maintenance/records/{vaultId}/audit` |
| Vault workbench audit | `GET /api/vault/maintenance/workbench/{wbId}/audit` |
