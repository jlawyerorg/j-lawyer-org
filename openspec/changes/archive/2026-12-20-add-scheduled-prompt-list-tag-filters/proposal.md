# Change: List tags in the tag filters of scheduled prompts

## Why
Scheduled prompts can select cases by case tags ("Akten mit Etikett", "Neue Dokumente") and new
documents by document tags. Only plain tags are offered there. Offices that organise their cases
with list tags (multi-value tags such as "Status" with the values "offen", "in Prüfung") cannot use
them to scope a schedule.

## What Changes
- The case and document tag tables of the schedule editor list every value of a list tag as a row
  of its own ("Etikett", "Wert"). List tags can only be selected with a concrete value; they no
  longer appear as plain tags.
- Tag filters store list tags as `name=value` next to plain tag names, still comma separated. No
  schema change.
- Case selection passes the wanted values to the existing case search with tag values; the
  document tag filter for new documents compares tag name and value.
- Restriction: tag names and values used in a filter must not contain `,` or `=`.

## Impact
- Affected specs: ai-scheduled-prompts
- Affected code: `ScheduleTargets` (server), `AiScheduleEditorDialog` (client), unit test
  `ScheduleTargetsTagFilterTest`
