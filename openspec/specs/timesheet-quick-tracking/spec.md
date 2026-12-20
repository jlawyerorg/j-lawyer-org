# timesheet-quick-tracking Specification

## Purpose
One-click time tracking from the case header: personal timesheet defaults in the user profile (rate, interval, activity), a play/stop button that starts a timesheet position (creating a project if needed) and a compact window to save or discard the stopped position.
## Requirements
### Requirement: Personal Timesheet Defaults
The user profile dialog SHALL provide a tab "Zeiterfassung" where the logged-in user can set a default hourly rate (one of the configured timesheet position templates, or none), a default interval in minutes (positive integer, or none) and a default activity text (optional). The values SHALL be stored as per-user settings and SHALL be shown again when the dialog is reopened.

#### Scenario: Save defaults
- **WHEN** the user selects the template "Anwalt 250 EUR", enters interval 6 and activity "Aktenbearbeitung" and saves the profile
- **THEN** reopening the profile dialog SHALL show these three values in the tab "Zeiterfassung"

#### Scenario: Invalid interval
- **WHEN** the user enters an interval that is not a positive integer
- **THEN** the dialog SHALL reject saving with a hint and SHALL NOT store the value

#### Scenario: Deleted template
- **WHEN** the stored default template no longer exists
- **THEN** the dialog SHALL show no default rate and the quick start SHALL treat the default rate as not configured

### Requirement: Timesheet Quick Start Panel in Case Header
The case header SHALL contain a new glass panel directly left of the top-right header panel. It SHALL contain, in this order, a play button with a white play icon and the existing "Zeit erfassen" stopwatch button, which SHALL be removed from the top-right panel and keep its behaviour. Both buttons SHALL be disabled when the case is read-only or archived.

#### Scenario: Header layout
- **WHEN** a case is opened
- **THEN** the header SHALL show the new panel with the play button first and the stopwatch button second, left of the panel with the remaining header buttons

### Requirement: Quick Start Project Resolution
On click of the play button, the client SHALL determine the timesheet project to book on among the open projects of the case: the project with a running booking of the logged-in user, else the project of the user's most recently stopped booking, else the first open project of the case. If the case has no open project, the client SHALL create one only when the user has a default rate and a default interval configured; the new project SHALL be named `<file number> <short title>`, be open, not limited, and use the user's default interval. Otherwise the client SHALL show a clear hint naming the missing defaults and where to configure them, and SHALL abort.

#### Scenario: No project, defaults missing
- **WHEN** the case has no open timesheet project
- **AND** the user has no default rate or no default interval configured
- **THEN** a hint SHALL explain that the defaults must be set in the user profile tab "Zeiterfassung"
- **AND** no project and no booking SHALL be created

#### Scenario: No project, defaults set
- **WHEN** the case "123/26" with short title "Meier ./. Müller" has no open timesheet project
- **AND** the user has default rate and interval 6 configured
- **THEN** a project "123/26 Meier ./. Müller" with interval 6, status open and no limit SHALL be created
- **AND** a booking SHALL be started in it according to the booking start rules

#### Scenario: Several open projects
- **WHEN** the case has two open projects and the user's last booking is in the second
- **THEN** the new booking SHALL be started in the second project

### Requirement: Quick Start Booking Start
When starting a booking in the resolved project, the client SHALL use the user's default rate and default activity if the user has no booking in that project, and otherwise the rate and activity of the user's most recent booking in that project. The rate SHALL be resolved to the current position template (price and tax rate from the template). If no rate can be resolved or the rate is not allowed in the project, the client SHALL show a hint and SHALL NOT start a booking. If parallel-booking warnings are enabled on the server and the user has running bookings in other cases, the client SHALL show the same warning as the timesheet log dialog before starting.

#### Scenario: First booking of the user in the project
- **WHEN** the project has no booking of the logged-in user
- **THEN** a booking SHALL be started now with the default rate and default activity

#### Scenario: Follow-up booking
- **WHEN** the user's last booking in the project used rate "Anwalt 250 EUR" and activity "Schriftsatz"
- **THEN** a new booking SHALL be started now with rate "Anwalt 250 EUR" and activity "Schriftsatz"

#### Scenario: Rate not allowed
- **WHEN** the resolved rate is not among the allowed positions of the project
- **THEN** a hint SHALL name the rate and the project and no booking SHALL be started

#### Scenario: No default rate with existing project
- **WHEN** the project has no booking of the user and the user has no default rate configured
- **THEN** a hint SHALL point to the user profile tab "Zeiterfassung" and no booking SHALL be started

### Requirement: Running Booking Indicator
While the logged-in user has a running booking in an open project of the case, the play button SHALL be shown as a stop button whose icon and elapsed time (since start, next to the icon) blink between j-lawyer green and white, the time being updated continuously. This SHALL also apply to bookings started outside the play button (e.g. in the timesheet log dialog or in an earlier session), and the indicator SHALL follow starts and stops made elsewhere.

#### Scenario: Started via play button
- **WHEN** the user starts a booking via the play button
- **THEN** the button SHALL turn into the blinking stop button with the elapsed time

#### Scenario: Started in the log dialog
- **WHEN** the user starts a booking for the case in the timesheet log dialog
- **THEN** the play button of the open case SHALL switch to the running indicator

#### Scenario: Stopped elsewhere
- **WHEN** the running booking is stopped in the timesheet log dialog
- **THEN** the button SHALL switch back to the play icon

### Requirement: Quick Stop Window
Clicking the running stop button SHALL stop the booking at that moment and open a compact window resembling one booking row of the timesheet log dialog, showing rate, activity and start/end timestamps with the duration, and offering "Speichern" and "Verwerfen". "Speichern" SHALL store the edited values; "Verwerfen" SHALL, after confirmation, delete the booking. Closing the window without a choice SHALL keep the stopped booking unchanged.

#### Scenario: Save after stop
- **WHEN** the user stops the booking, changes the activity to "Telefonat" and clicks "Speichern"
- **THEN** the booking SHALL be stored stopped with activity "Telefonat"
- **AND** the button SHALL show the play icon again

#### Scenario: Discard
- **WHEN** the user stops the booking and clicks "Verwerfen" and confirms
- **THEN** the booking SHALL be deleted

