## 1. Server
- [x] 1.1 `ScheduleSignature` with grouping key and template check, plus unit test `ScheduleSignatureTest`
- [x] 1.2 Named query `AiPromptSchedule.findByTargetType` and facade method
- [x] 1.3 DTO `AiScheduleOffer` and new methods on `AiScheduleServiceRemote` (with JavaDoc)
- [x] 1.4 Implementation in `AiScheduleService`: build offers, enable (resume or copy), disable (delete own schedules)

## 2. Client
- [x] 2.1 `ScheduleOfferMenu`: submenu with lazily loaded checkbox entries and a link to the detailed configuration
- [x] 2.2 Use the submenu in `ArchiveFilePanel`: the case Ingo popups and the document context menu

## 3. Templates for new documents
- [x] 3.1 `ScheduleSignature`: schedules for new documents are templates; the document tag filter is part of the signature
- [x] 3.2 `AiScheduleService`: case offers include offers for new documents; enabling copies onto the case without case tag filter
- [x] 3.3 `ScheduleOfferMenu`: separate group "für neue Dokumente in dieser Akte:", toggling with the template's target type

## 4. Verification
- [x] 4.1 Run `ScheduleSignatureTest`
- [x] 4.2 Manual test: enable and disable for a case, for new documents in a case and for a document, check other users' activations, check that users without the AI agent role do not see the menu
