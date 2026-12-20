# full-text-search Specification

## Purpose
TBD - created by archiving change update-lucene-9. Update Purpose after archive.
## Requirements
### Requirement: Supported Lucene Search Engine Version
The full-text search engine SHALL use a supported Apache Lucene 9.x release, pinned
centrally in the root `pom.xml` `dependencyManagement` using the canonical
`org.apache.lucene:*` Maven Central coordinates so the version is visible to CVE advisory
tooling (Dependabot). The version SHALL stay within the project's Java 17 toolchain
(Lucene 10+, which requires Java 21, is out of scope).

#### Scenario: Lucene artifacts resolve to a single 9.x version
- **WHEN** the reactor resolves `org.apache.lucene:lucene-core` and the other Lucene artifacts
- **THEN** every Lucene artifact resolves to the same pinned 9.x version from `dependencyManagement`, and the analyzers artifact is `lucene-analysis-common`

#### Scenario: Search version is advisory-visible
- **WHEN** dependency CVE tooling scans the declared coordinates
- **THEN** the Lucene version is reported as `org.apache.lucene:*:9.x` (real coordinates), not a synthetic or end-of-life-hidden version

### Requirement: Incompatible Search Index Is Cleared and Rebuilt On Demand
Because Lucene 9 cannot read an index written by Lucene 4, the system SHALL detect an
incompatible on-disk search index at startup and recover by clearing it and recreating an
empty index, rather than failing permanently or leaving search unusable. The system SHALL
NOT re-index automatically; the rebuild from the source documents SHALL be initiated by an
administrator. No case data is lost because the index is derived from documents already
stored in the case archive.

#### Scenario: Old-format index detected on startup
- **WHEN** the search component opens a `searchindex` directory written by an older Lucene major version (`IndexFormatTooOldException`)
- **THEN** it logs a prominent message instructing an administrator to start a full re-index, clears the index directory, recreates an empty writer, and the server starts successfully instead of leaving search uninitialized

#### Scenario: No automatic re-index
- **WHEN** the index has been cleared due to format incompatibility
- **THEN** the server does NOT start a re-index on its own and waits for an administrator to trigger it

#### Scenario: Admin-initiated re-index restores searchability
- **WHEN** an administrator triggers a full re-index after the index was cleared
- **THEN** documents are re-indexed via the existing re-index mechanism and the indexed document count grows to match the stored documents

### Requirement: Fielded Search for Document Metadata
Full-text search SHALL support a `field:value` query prefix for the document metadata
fields filename (`dateiname`), case name (`akte`), case number (`az`), document title
(`bezeichnung`), document keywords (`schlagwort`) and correspondent name (`von`), in
addition to the default full-text search over document content. Metadata fielded matches
SHALL be case-insensitive and support `*`/`?` wildcards. The `schlagwort` field SHALL match
against each keyword of a document individually.

A metadata value without wildcards SHALL match as a substring of the field, because the
keyword index fields hold the whole filename/case name as a single term and an exact match
would otherwise require the user to type the complete value. Enclosing the value in double
quotes SHALL request an exact match of the whole field value instead. Double quotes SHALL
be treated as syntax and never as part of the searched value; wildcards inside quotes SHALL
still apply.

Any query without a recognized field prefix SHALL continue to be treated as literal
full-text against the document content, and SHALL additionally match the document title
and keywords, with query-syntax special characters escaped so arbitrary input cannot cause
a parse error. Metadata fielded search relies on non-analyzed keyword index fields, so it
takes effect only for documents indexed after the change (a full re-index is required).
When the metadata of a document changes, its index entry SHALL be updated without
re-extracting the document text.

#### Scenario: Search by filename
- **WHEN** a user searches for `dateiname:quittung`
- **THEN** documents whose filename contains `quittung` (case-insensitive) are returned, and documents that merely mention it in their content are not

#### Scenario: Exact filename search
- **WHEN** a user searches for `dateiname:"test.pdf"`
- **THEN** only documents whose filename is exactly `test.pdf` (case-insensitive) are returned

#### Scenario: Wildcard filename search
- **WHEN** a user searches for `dateiname:*.pdf`
- **THEN** documents whose filename ends with `.pdf` (case-insensitive) are returned

#### Scenario: Quoted wildcard pattern
- **WHEN** a user searches for `dateiname:"*2026-08-??_Quittung*"`
- **THEN** the quotes are stripped, the wildcards still apply, and the result is identical to the same pattern without quotes

#### Scenario: Plain text search is unchanged and robust
- **WHEN** a user searches without a recognized field prefix (e.g. `Vertrag 2024` or text containing special characters like `:` or `(`)
- **THEN** the input is searched as literal full-text against the document content and does not raise a query parse error

#### Scenario: Search by keyword
- **WHEN** a user searches for `schlagwort:frist`
- **THEN** documents having a keyword containing `frist` (case-insensitive) are returned

#### Scenario: Search by title
- **WHEN** a user searches for `bezeichnung:"Klageerwiderung Beklagter"`
- **THEN** only documents whose title is exactly "Klageerwiderung Beklagter" (case-insensitive) are returned

#### Scenario: Plain search finds title
- **WHEN** a user searches for `Klageerwiderung` and a document has this word only in its title
- **THEN** the document is returned

#### Scenario: Metadata change updates the index
- **WHEN** a user adds the keyword `Beweis` to an indexed document
- **THEN** a subsequent search for `schlagwort:beweis` returns the document without a full re-index

### Requirement: Metadata Matches Are Not Presented as Relevance
A search hit SHALL carry whether its score is relevance-ranked, and clients SHALL NOT
present a match percentage for hits that are not. A metadata field match is
constant-scoring: every hit receives the same Lucene score, so the score carries no
information about how well a document matches, and normalizing it against the best hit
makes every single hit appear as a 100% match.

#### Scenario: Field search hides the match percentage
- **WHEN** a user runs a metadata field search (e.g. `dateiname:*quittung*`) in the desktop client
- **THEN** the result rows show no match percentage, instead of showing 100% for every hit

#### Scenario: Content search keeps its ranking
- **WHEN** a user runs a full-text content search
- **THEN** the hits are returned relevance-ranked and the client shows each hit's score relative to the best hit

#### Scenario: REST clients can tell the difference
- **WHEN** a REST client calls `GET /v8/search/fulltext`
- **THEN** each returned hit states whether its score is relevance-ranked

### Requirement: Administrative Re-Index via REST API
The REST API SHALL provide an administrator-only endpoint, under the "Search" category, to
start a full re-index of the document search index, so the rebuild can be initiated
without the desktop client. The endpoint SHALL reuse the existing asynchronous re-index
mechanism and SHALL NOT block on completion.

#### Scenario: Admin triggers re-index over REST
- **WHEN** an authenticated user with the administrator role calls `POST /v8/search/reindex`
- **THEN** a full re-index is started asynchronously and the endpoint responds with an accepted status without waiting for the rebuild to finish

#### Scenario: Non-admin is rejected
- **WHEN** a user without the administrator role calls `POST /v8/search/reindex`
- **THEN** the request is rejected as unauthorized and no re-index is started

#### Scenario: Endpoint documented under "Search"
- **WHEN** the generated `swagger.json` is inspected
- **THEN** the re-index operation appears under the "Search" tag alongside the fulltext search operation

### Requirement: Search Behavior Preserved Across the Upgrade
The externally observable search behavior SHALL be preserved across the Lucene upgrade:
the `SearchAPI` operations (add, update, remove, search, delete-all, document count,
re-open) keep their method signatures and semantics, and full-text search continues to
return scored hits with highlighted text fragments. No EJB remote interface or REST API
signature changes as part of this upgrade.

#### Scenario: Query returns scored, highlighted hits
- **WHEN** a user performs a full-text search after the upgrade and re-index
- **THEN** matching documents are returned with a relevance score and an HTML-highlighted text fragment, as before

#### Scenario: Caller contracts unchanged
- **WHEN** `SearchService` and `SearchIndexProcessor` call the search component
- **THEN** they use the same `SearchAPI` method signatures as before the upgrade (the Lucene API changes are contained inside `SearchAPI`)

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

