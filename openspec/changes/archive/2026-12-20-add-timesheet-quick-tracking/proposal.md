# Change: Zeiterfassung per Play/Stop direkt aus dem Aktenkopf

## Why
Starting a time booking today means opening the "Zeit erfassen" dialog, picking a project and a
rate, and pressing start. For the common case "I start working on this case now" this is too many
steps. Users want a one-click start/stop in the case header, driven by personal defaults.

## What Changes
- **User profile**: new tab "Zeiterfassung" in `UserProfileDialog` with three per-user defaults:
  - default hourly rate: one of the configured timesheet position templates
  - default interval ("Taktung") in minutes
  - default activity text
  Stored as user settings (`user.timesheet.default.*`), no schema change.
- **Case header**: a new `GlassCardPanel` left of the existing top-right header panel
  (`pnlHeaderRight`). It contains, in this order, a new white play button and the existing
  stopwatch button `cmdTimesheetLog` (moved out of `pnlHeaderRight`, behaviour unchanged).
- **Play button behaviour**:
  - Picks the project of the case the user last booked in (a running booking wins); without a
    booking of the user, the first open project of the case.
  - No open project: if default rate or default interval is missing, show a clear hint and abort;
    otherwise create a project named `<Aktenzeichen> <Kurzrubrum>` (open, not limited, interval =
    user default) and continue.
  - No booking of the user in the project: start a booking with the default rate and default
    activity. Otherwise start a booking with rate and activity of the user's last booking.
  - If the rate is not allowed in the project, show a hint and abort.
  - While a booking runs, the button is a stop button with the elapsed time, both blinking
    j-lawyer green / white. It also shows a booking that was started elsewhere (log dialog,
    earlier session) and follows start/stop changes made elsewhere.
- **Stop**: stopping via the button stops the booking and opens a compact window similar to one
  booking row of the log dialog (rate, activity, start/end timestamps) with "Speichern" and
  "Verwerfen". "Verwerfen" deletes the booking.

## Impact
- Affected specs: new capability `timesheet-quick-tracking`
- Affected code:
  - common: `UserSettingsKeys` (new keys)
  - client: `UserProfileDialog` (+ `.form`),
    `ArchiveFilePanel` (+ `.form`), new `TimesheetQuickStopDialog` (+ `.form`), new
    `TimesheetQuickStart` (controller of the header button)
  - server: none expected; existing `ArchiveFileServiceRemote` timesheet methods
    (`getTimesheets`, `addTimesheet`, `getLastTimesheetPositions`, `timesheetPositionStart`,
    `timesheetPositionStop`, `timesheetPositionSave`, `removeTimesheetPosition`) and
    `TimesheetServiceRemote.getPositionTemplatesForTimesheet` are sufficient
