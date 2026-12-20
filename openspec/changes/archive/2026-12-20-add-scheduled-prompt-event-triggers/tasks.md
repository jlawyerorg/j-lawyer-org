## 1. Server
- [x] 1.1 Trigger constants and `source_filter` in `AiPromptSchedule`, Flyway `V3_6_0_71__AiScheduleEventTriggers.sql`
- [x] 1.2 `ScheduleTrigger`: event triggers due on every poll, no time fields
- [x] 1.3 `ScheduleTarget` event targets with hashed identity; `ScheduleTargets.resolveEvents` for e-mail, beA and scans
- [x] 1.4 `EmailServiceLocal.listInboxMessagesSince` and `MailMessageDTO.receivedDate`
- [x] 1.5 `AiScheduleRunner`: first run sets the starting point, context per e-mail / beA message / scan, watermark, no history for empty checks
- [x] 1.6 `AiScheduleService.saveSchedule`: normalise event schedules, reset the starting point on trigger or source change, chat prompts only
- [x] 1.7 Unit tests `ScheduleTriggerTest`, `ScheduleSignatureTest`, `ScheduleEventTargetsTest`

## 2. Client
- [x] 2.1 `AiScheduleEditorDialog` (+ .form): new trigger types, hint, mailbox / postbox selection, suggested e-mail tools
- [x] 2.2 `AiScheduleDialog`: trigger and target descriptions

## 3. Verification
- [x] 3.1 Run the unit tests
- [x] 3.2 Manual test per trigger: first run sets the starting point only; a new item is processed exactly once; the client's new mail indicator is unaffected
- [x] 3.3 Check whether fetching a beA message through beAstie changes its read status
