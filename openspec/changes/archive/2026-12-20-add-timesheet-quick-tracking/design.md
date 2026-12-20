# Design: add-timesheet-quick-tracking

## Context
Data model (unchanged):
- `Timesheet` = project per case, carries the interval (`interval`, minutes), `limited`/`limit`,
  `status` (10 open / 20 closed).
- `TimesheetPosition` = booking. The "Stundensatz" is the template **name** in `name`;
  `unitPrice`/`taxRate` are copied from the template. The activity is `description`.
  Running = `started != null && stopped == null`.
- `TimesheetPositionTemplate` = configured rate (id, name, description, unitPrice, taxRate);
  `timesheet_tpls_allowed` restricts templates per project.

## Decisions

### User defaults as user settings
Keys in `UserSettingsKeys`:
- `user.timesheet.default.template` – id of the `TimesheetPositionTemplate` ("" = none)
- `user.timesheet.default.interval` – minutes as integer string ("" = none)
- `user.timesheet.default.activity` – free text ("" = none)

The rate is stored by template **id** (stable against renames) and resolved to the template at
use time. An id that no longer resolves counts as "not configured". The interval combo is
filled from the option group `timesheet.intervalminutes` (as in `TimesheetDialog`) and is
editable; only positive integers are accepted. Values are read defensively (no bare
`getSettingAsInt`, which throws on malformed values).

### Project selection
`getOpenTimesheets(caseId)` + `getLastTimesheetPositions(caseId, me)`:
1. a running booking of the user in an open project of the case → that project (button shows
   "running");
2. else the project of the user's booking with the latest `stopped`;
3. else the first open project of the case (projects have no creation date; the server returns
   them sorted by name);
4. else no project → auto-create.
Closed projects are never used.

### Auto-created project
`name = fileNumber + " " + name(Kurzrubrum)` (trimmed; Kurzrubrum may be empty), `interval` =
user default, `limited=false`, `limit=0`, `status=STATUS_OPEN`, created via `addTimesheet`, which
already allows all templates. No "Zeiten abrechnen" follow-up prompt (unlike `TimesheetDialog`).

### Starting a booking
Always a fresh position (`id == null`) via `timesheetPositionStart`:
- `name`/`unitPrice`/`taxRate` from the resolved template (default template, or the template
  whose name equals the last booking's `name`); `description` = default activity or last
  booking's description.
- The template must be in `getPositionTemplatesForTimesheet(projectId)`; otherwise hint + abort.
  This also covers a last booking whose rate was since removed.
- Using a fresh position instead of `timesheetPositionStart` with the old id keeps current
  template prices and keeps the server's "one open position per user and project" check.
- If the server setting `SERVERCONF_TIMESHEET_PARALLELLOGS_WARNING` is on and the user has
  running bookings in other cases, show the same warning as `TimesheetLogDialog` before starting.

### Stopping
Click on the running button → `timesheetPositionStop` immediately (end time fixed at the click),
then open `TimesheetQuickStopDialog` (modal, compact): rate combo (allowed templates), activity
text with the existing description suggestions, start/end `DateTimeEditPanel`s, duration label.
- "Speichern" → `timesheetPositionSave` with the edited values.
- "Verwerfen" → confirmation, then `removeTimesheetPosition`.
- Closing the window keeps the stopped booking as it is.

### Header UI and running state
- New `GlassCardPanel` (e.g. `pnlHeaderTimesheet`) placed between `lblPanelTitle` and
  `pnlHeaderRight` in both GroupLayout groups (`.form` updated accordingly).
- Play button and `cmdTimesheetLog` are passed to `EditorStyle.styleHeaderButtons`, so the play
  icon is tinted white like the other header icons.
- Running: a `javax.swing.Timer` (500 ms) toggles stop icon and elapsed-time text (`h:mm:ss`,
  shown as button text) between j-lawyer green (`UiColors.ACCENT`, #97bf0d) and white. Header
  buttons are FlatLaf toolbar buttons without own background, so the colour change is done on
  icon and text. The timer runs only while a booking runs.
- State is (re)loaded when the case is opened and on `Event.TYPE_OPENTIMESHEETPOSITIONS`
  (`ArchiveFilePanel` subscribes). After start/stop the button triggers `TimesheetsTimerTask` so
  the footer chip and other panels refresh.
- Enabled under the same conditions as `cmdTimesheetLog` (not read-only, not archived).
- Loading the state (case opened, events) runs off the EDT (SwingWorker, results of outdated
  loads are dropped). Start/stop run on the EDT with a wait cursor, like the existing log dialog,
  because they may show hints and confirmations; the button is disabled meanwhile.
- Logic lives in `TimesheetQuickStart` (controller for the header button); `ArchiveFilePanel` only
  forwards case, read-only state, events and clicks.

## Risks / Trade-offs
- Template matching for the last booking is by name (positions store no template id). Renamed
  templates lead to the "not allowed" hint; acceptable.
- Auto-creation could create unwanted projects if the user clicks by accident; mitigated by only
  creating when no open project exists.
