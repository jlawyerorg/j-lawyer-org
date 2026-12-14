## 1. Server
- [x] 1.1 `ScheduleTargets`: parse `name=value` entries, search cases with tag values, match document tags by name and value
- [x] 1.2 Unit test `ScheduleTargetsTagFilterTest`

## 2. Client
- [x] 2.1 `AiScheduleEditorDialog`: tag tables with a row per list tag value, stored as `name=value`

## 3. Verification
- [ ] 3.1 Run `ScheduleTargetsTagFilterTest` and `ScheduleSignatureTest`
- [ ] 3.2 Manual test: schedule for cases with a list tag value and for new documents with a document list tag value
