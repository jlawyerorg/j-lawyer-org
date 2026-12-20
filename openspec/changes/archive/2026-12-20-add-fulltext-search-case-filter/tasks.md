## 1. Search engine
- [x] 1.1 `SearchAPI.search(query, maxDocs, archiveFileId)` with a Lucene `FILTER` clause on the case id (via the indexing analyzer); the existing two-argument method delegates to it
- [x] 1.2 `SearchService.search(query, maxDocs, caseId)` passes the case id to the index; ACL and exact case-id check are kept
- [x] 1.3 Add the overload to `SearchServiceLocal`, add JavaDoc to `SearchServiceRemote`

## 2. REST
- [x] 2.1 Optional `caseId` query parameter on `GET /v8/search/fulltext` (swagger `@ApiParam`)
- [x] 2.2 Case access check: 404 for unknown case, 403 if access is denied
- [x] 2.3 Update JavaDoc / `@ApiResponses`

## 3. Tests
- [x] 3.1 `SearchAPICaseFilterTest`: case filter not crowded out by other cases, maxDocs, field search + case, unknown case, stemmed ids
- [ ] 3.2 Manual: REST call with/without `caseId`, foreign case (403), unknown case (404), desktop client search within a case
