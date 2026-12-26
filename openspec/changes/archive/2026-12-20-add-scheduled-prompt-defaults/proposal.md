# Change: Default prompts for scheduled execution

## Why
Scheduled prompts (change `add-scheduled-ingo-prompts`) only pay off when an office has suitable
prompts. Writing robust prompts for unattended runs is demanding: deadline handling, duplicate
checks, never sending e-mail, and no output when there is nothing to report. Shipping a set of
proven prompts for recurring office routines lets offices start right away.

## What Changes
- **New default prompts**, shipped with Flyway migration `V3_6_0_70`. All 13 are chat prompts
  flagged "scheduled only", in sub menu "Zeitgesteuert", "Zeitgesteuert/Akte" or
  "Zeitgesteuert/Dokument" depending on the reference object, using the assistant's default model, and
  share a system prompt with the rules for unattended runs.
  - Office-wide, without context:
    - Fristen-Frühwarnung
    - Wochenrückblick
    - Überfällige Wiedervorlagen
    - Nicht abgerechnete Zeiterfassung (older than two months)
  - Per case:
    - Sachstand als E-Mail-Entwurf (to the responsible lawyer)
    - Untätigkeits-Check
    - Mandanten-Zwischenbericht (e-mail draft to the client)
    - Verjährungsprüfung
  - Per new document:
    - Posteingang klassifizieren
    - Fristen aus Posteingang
    - Eingangszusammenfassung (as a Verfügung in the case)
    - Antwortentwurf auf Gegnerschreiben
    - Kostenrechnung erkennen

  No schedules are created. Each office configures trigger, target and allowed tools; the
  migration header documents the recommended setup.
- **Tool `create_instant_message`:**
  - `caseId` becomes optional. Without a case, a general office message without case context is
    created.
  - New optional parameter `recipients` takes several users to mention, comma separated.
- **Tool `get_open_timesheets`:** new optional parameter `unbilledOlderThanDays`. It returns only
  open timesheets with uninvoiced positions older than N days. For each timesheet it adds the
  count, sum and oldest date of these positions, and the users who recorded them.
- Both tool changes are applied identically on the server (scheduled runs) and in the client's
  ToolRegistry (interactive chat).

## Impact
- Affected specs:
  - `ai-scheduled-prompts`
  - `ai-assistant-integration`
- Affected code:
  - Migration `V3_6_0_70__ScheduledPromptDefaults.sql`
  - Server: `ServerToolDefinitions`, `CaseContactTools`, `GeneralTools`
  - Client: `ToolRegistry`
