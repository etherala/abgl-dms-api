# Document type maintenance API

Base path: `/api/document-types/maintenance`. All maintenance routes require normal application authentication.

The existing `GET /api/document-types?categoryCode=...` lookup remains unchanged and continues to return only active approved document types. Maintenance uses `document_type_id` as its stable record identifier and `document_type_code` as the immutable natural key.

## Workflow

| Action | Endpoint | Result |
|---|---|---|
| Search | `POST /search` | Paged workbench and approved records |
| Read current record | `GET /records/{id}` | Workbench details if present, otherwise the approved master record |
| Read approved version | `GET /records/{id}/approved` | Reads master even when an edit is pending |
| Read archived versions | `GET /records/{id}/history` | Previous approved snapshots from AU |
| Save new draft | `POST /records/draft` | Inserts a WB row with status `I`; the database generates `document_type_id` |
| Start edit draft | `POST /records/{id}/draft` | Copies the approved record to WB with the same ID and next version, status `I` |
| Update draft | `PUT /workbench/{id}/draft` | Saves an `I` or `R` draft, resetting it to `I` |
| Submit draft | `POST /workbench/{id}/submit` | Moves an `I` or `R` draft to `P` |
| Edit approved record directly | `PUT /records/{id}` | Creates a next-version `P` workbench request |
| Pending checker list | `GET /pending` | Returns workbench rows in status `P` |
| Approve | `POST /workbench/{id}/approve` | Promotes first version or archives then updates the approved master; removes WB |
| Reject | `POST /workbench/{id}/reject` | Sets WB status to `R`; master and AU are unchanged |
| Delete draft | `DELETE /workbench/{id}` | Physically deletes only an `I` or `R` WB row; master and AU are unchanged |
| Read audit history | `GET /records/{id}/audit` | Shared `app_audit` history for the record and its workbench request |
| Read workbench audit | `GET /workbench/{id}/audit` | Same shared `app_audit` history |

The maker who submitted a request cannot approve or reject it. A pending request cannot be edited or deleted. Draft deletion is not an approved-record delete action; approved rows and their archived versions are never removed by this endpoint.

## Request

Create and edit endpoints accept the same camelCase fields:

```json
{
  "documentTypeCode": "LEGAL_DOC",
  "documentCategory": "LEGAL",
  "documentTypeName": "Legal document",
  "description": "Legal and signed documents",
  "retentionPeriodValue": 5,
  "retentionPeriodUnit": "Y",
  "masterRetentionCode": "LEGAL-5Y",
  "criticalIndicator": false,
  "approvalType": "MAKER_CHECKER",
  "expiryTrackingIndicator": true,
  "expiryDateMandatory": true,
  "advanceWarningDays": 30,
  "escalationDays": 7,
  "physicalStorageRequired": true,
  "defaultStorageType": "PHYSICAL",
  "isActive": true
}
```

`documentTypeCode`, `documentCategory`, `documentTypeName`, and `approvalType` are required. The category must exist in the active metadata `DOC_CATEGORY` list. Approval types are `AUTO` and `MAKER_CHECKER`. `expiryDateMandatory=true` requires `expiryTrackingIndicator=true`. Retention values and warning/escalation days must be nonnegative when supplied.

The API uses retention-unit codes `D`, `M`, `Y`, and `P` (days, months, years, permanent); full values `DAYS`, `MONTHS`, `YEARS`, and `PERMANENT` are accepted as input aliases. The repository translates between those API/workbench values and the master table’s long-form constraint values; AU snapshots store the abbreviated codes required by the supplied DDL.

## Search

All fields are optional. Text filters are case-insensitive partial matches. Page defaults to `0`, size to `25`, maximum `200`.

```json
{
  "documentTypeCode": "LEGAL",
  "documentCategory": "LEGAL",
  "documentTypeName": "document",
  "status": "P",
  "isActive": true,
  "page": 0,
  "size": 25
}
```

Statuses are `I` (draft), `P` (pending), `R` (rejected), and `A` (approved). A workbench record takes precedence over its corresponding master row in an unfiltered or workbench-status search; filter by `A` to retrieve approved master records while an edit is pending.

## Promotion and history

First approval inserts the existing WB `document_type_id` into master. An approved edit uses the same ID and next version. On subsequent approval, the complete old master snapshot is inserted into AU with `archived_by` set to the checker before master is updated. Approval, archival, master update, WB removal, and audit-code promotion happen in one transaction. Rejection and draft deletion do not change master or AU.

Audit responses use the common bare-array camelCase contract documented in [app-audit-api.md](app-audit-api.md).
