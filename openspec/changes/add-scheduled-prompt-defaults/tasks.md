## 1. Tools
- [x] 1.1 `create_instant_message`: optional `caseId` (general message), new `recipients` parameter (server and client)
- [x] 1.2 `get_open_timesheets`: new `unbilledOlderThanDays` filter with unbilled count, sum, oldest date and principals (server and client)

## 2. Default prompts
- [x] 2.1 Migration `V3_6_0_70__ScheduledPromptDefaults.sql` with 13 scheduled-only chat prompts and a shared system prompt
- [x] 2.2 Recommended trigger, target and tools documented in the migration header

## 3. Verification
- [ ] 3.1 `ServerToolDefinitionsTest`: server and client parameters are identical
- [ ] 3.2 After deployment, the prompts appear under "Zeitgesteuert", "Zeitgesteuert/Akte" and "Zeitgesteuert/Dokument" with "nur zeitgesteuert" set
- [ ] 3.3 Test one prompt per category with "Jetzt ausführen": A4, A5, B1, D2, D3
