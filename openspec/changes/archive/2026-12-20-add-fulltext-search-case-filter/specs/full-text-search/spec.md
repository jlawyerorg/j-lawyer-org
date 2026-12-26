## ADDED Requirements

### Requirement: Case-Scoped Full-Text Search
Full-text search SHALL support restricting a search to the documents of a single case. The
restriction SHALL be applied as part of the index query, so that the maximum number of hits
applies to the hits of that case only and hits from other cases can not push them out of the
result. The case restriction SHALL combine with plain text queries as well as with metadata
fielded queries (`field:value`). The caller's case access restrictions SHALL continue to apply.

The REST endpoint `GET /v8/search/fulltext` SHALL accept an optional query parameter `caseId`.
If `caseId` is set, the endpoint SHALL check the caller's access to the case and respond with
HTTP 404 if the case does not exist and HTTP 403 if the caller has no access to it. If `caseId`
is omitted or blank, the endpoint SHALL behave as before and search all cases the caller has
access to.

#### Scenario: Frequent term within one case
- **WHEN** a user searches for a term that occurs in many documents of other cases, with `caseId` set to a case containing a few matching documents and `maxDocs` lower than the number of matches in the other cases
- **THEN** all matching documents of the requested case are returned and no documents of other cases

#### Scenario: Fielded search within one case
- **WHEN** a user searches for `dateiname:quittung` with `caseId` set
- **THEN** only documents of that case whose filename contains `quittung` are returned

#### Scenario: Search without caseId is unchanged
- **WHEN** a client calls `GET /v8/search/fulltext` without `caseId`
- **THEN** the result is the same as before this change (search across all accessible cases)

#### Scenario: Case without access
- **WHEN** a client calls `GET /v8/search/fulltext` with the id of a case the caller has no access to
- **THEN** the endpoint responds with HTTP 403

#### Scenario: Unknown case
- **WHEN** a client calls `GET /v8/search/fulltext` with the id of a case that does not exist
- **THEN** the endpoint responds with HTTP 404
