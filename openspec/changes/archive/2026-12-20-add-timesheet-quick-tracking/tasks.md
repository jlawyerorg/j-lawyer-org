## 1. User defaults
- [x] 1.1 Add `CONF_TIMESHEET_DEFAULT_TEMPLATE`, `CONF_TIMESHEET_DEFAULT_INTERVAL`, `CONF_TIMESHEET_DEFAULT_ACTIVITY` to `UserSettingsKeys`
- [x] 1.2 Add tab "Zeiterfassung" to `UserProfileDialog` (+ `.form`): template combo (incl. empty entry), editable interval combo from `timesheet.intervalminutes`, activity text with description suggestions
- [x] 1.3 Load/save the three settings; validate interval as positive integer; texts as literals like the other tabs of the dialog

## 2. Header panel
- [x] 2.1 Add new `GlassCardPanel` left of `pnlHeaderRight` in `ArchiveFilePanel` (+ `.form`), move `cmdTimesheetLog` into it, add play button as first element
- [x] 2.2 Include the play button in `EditorStyle.styleHeaderButtons`; enable/disable together with `cmdTimesheetLog`
- [x] 2.3 Implement running display: blinking green/white stop button + elapsed time label, timer lifecycle

## 3. Start/stop logic
- [x] 3.1 Project selection (running → last booking → first open project → none)
- [x] 3.2 Auto-create project from user defaults, hint + abort when defaults are missing
- [x] 3.3 Resolve rate/activity (defaults vs. last booking), allowed-template check with hint + abort
- [x] 3.4 Parallel-booking warning when `SERVERCONF_TIMESHEET_PARALLELLOGS_WARNING` is on
- [x] 3.5 Start via `timesheetPositionStart`, stop via `timesheetPositionStop`, button disabled and wait cursor while pending; state loads async
- [x] 3.6 Subscribe to `TYPE_OPENTIMESHEETPOSITIONS`, refresh state on case load and on events; trigger `TimesheetsTimerTask` after start/stop

## 4. Stop window
- [x] 4.1 New `TimesheetQuickStopDialog` (+ `.form`): rate, activity, start/end, duration, "Speichern", "Verwerfen"
- [x] 4.2 Save via `timesheetPositionSave`; discard with confirmation via `removeTimesheetPosition`; close keeps booking

## 5. Validation
- [x] 5.1 Manual test of all scenarios in the spec (no project / missing defaults / defaults set / no booking / last booking / not allowed rate / running from log dialog / discard)
