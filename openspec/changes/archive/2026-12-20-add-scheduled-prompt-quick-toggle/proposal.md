# Change: Switch scheduled prompts on for a case or document with one click

## Why
Setting up a scheduled prompt always requires choosing the prompt and configuring the trigger in
the schedule editor, even when exactly the same configuration already runs for other cases. When
the same routine (e.g. "deadline check, daily 07:00 Mon–Fri") is wanted for many cases or
documents, users have to repeat the same steps every time.

## What Changes
- In addition to the detailed configuration, the case and document context menus get a
  submenu "Zeitgesteuerte Prompts".
- Existing schedules of all users that target a single case (`CASE`) serve as templates for the
  case menu. Schedules that target a single document (`DOCUMENT`) serve as templates for the
  document menu. One-time triggers, tag filters and "new documents" targets are not offered.
- Schedules with the same prompt, assistant configuration and trigger form **one** checkbox entry.
  The entry is labelled with the prompt name and the trigger in words, e.g.
  "Fristenprüfung, täglich 07:00 Mo–Fr".
- Ticking an entry creates a copy of the template for this case or document. The copy belongs to
  the current user and is validated like any other schedule. Unticking deletes the current user's
  matching schedules for this target. Entries that only other users have activated appear ticked
  but disabled, with the owners in the tooltip.
- New remote methods on `AiScheduleServiceRemote`: `getScheduleOffersForCase`,
  `getScheduleOffersForDocument`, `enableScheduleOffer` and `disableScheduleOffer`, plus the DTO
  `AiScheduleOffer`. No schema change: offers are grouped by a computed signature.

## Impact
- Affected specs: `ai-scheduled-prompts`, introduced by change `add-scheduled-ingo-prompts`.
- Affected code:
  - `AiScheduleService` and its remote interface
  - `ScheduleSignature` (new)
  - `AiPromptSchedule` (named query) and its facade
  - client: `ScheduleOfferMenu` (new), `AiScheduleDialog` and `ArchiveFilePanel`
