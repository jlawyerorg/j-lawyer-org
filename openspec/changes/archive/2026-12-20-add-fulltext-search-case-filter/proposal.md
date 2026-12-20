# Change: Case-scoped full-text search via REST (Issue #3659)

## Why
`GET /v8/search/fulltext` only searches the whole firm. External UIs connected via REST want to search the documents of a single case, like the desktop client does from within a case. In addition, the existing case-scoped service method (`SearchService.search(query, maxDocs, caseId)`) only filtered by case **after** a global Lucene search limited to `maxDocs * 5` hits. For frequent terms, hits from other cases therefore pushed out the hits of the requested case. This also affected the desktop client's search within a case.

## What Changes
- Search engine: `SearchAPI.search(query, maxDocs, archiveFileId)` restricts the Lucene query to the case (non-scoring `FILTER` clause), so `maxDocs` applies to the hits of that case only. The analyzed id field is queried via the indexing analyzer, so no re-index is required.
- `SearchService.search(query, maxDocs, caseId)` uses the index filter and keeps the exact case-id check and the ACL filter. The overload is now also available on `SearchServiceLocal`.
- REST: optional query parameter `caseId` on `GET /v8/search/fulltext`. If it is set, access to the case is checked (403 if denied, 404 if the case does not exist). Without `caseId`, the behaviour is unchanged (backwards compatible).

## Impact
- Affected specs: `full-text-search`
- Affected code:
  - `j-lawyer-server/j-lawyer-server-ejb/src/main/java/org/jlawyer/search/SearchAPI.java`
  - `j-lawyer-server/j-lawyer-server-ejb/src/main/java/com/jdimension/jlawyer/services/SearchService.java`, `SearchServiceLocal.java`
  - `j-lawyer-server-api/src/main/java/com/jdimension/jlawyer/services/SearchServiceRemote.java` (JavaDoc only)
  - `j-lawyer-server/j-lawyer-io/src/main/java/org/jlawyer/io/rest/v8/SearchEndpointV8.java`, `SearchEndpointLocalV8.java`
