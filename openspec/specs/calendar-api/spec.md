# calendar-api Specification

## Purpose
Defines the REST API endpoint for retrieving calendar entries (reviews/events) within a specified date range. This capability enables external systems and mobile applications to efficiently query calendar data for specific time periods, supporting calendar view displays, offline synchronization, and dashboard integrations.
## Requirements
### Requirement: Date Range Query Endpoint
The REST API SHALL provide an endpoint to retrieve calendar entries within a specified date range.

#### Scenario: Retrieve open events for a date range
**Given** an authenticated user with access to one or more cases
**When** the client sends a GET request to `/j-lawyer-io/rest/v4/cases/duedates/range?from={fromDate}&to={toDate}`
**Then** the API SHALL return a JSON array of calendar entries where `beginDate >= fromDate AND beginDate <= toDate`
**And** the results SHALL only include entries for cases the user has permission to access
**And** the response status SHALL be 200 OK

#### Scenario: Invalid date format
**Given** an authenticated user
**When** the client sends a GET request with invalid date format
**Then** the API SHALL return status 400 Bad Request
**And** the response SHALL include an error message describing the expected date format

### Requirement: Date Format Support
The endpoint SHALL accept dates in ISO 8601 format or as epoch milliseconds.

#### Scenario: Accept ISO 8601 date format
**Given** an authenticated user
**When** the client sends `from=2024-01-01T00:00:00Z&to=2024-01-31T23:59:59Z`
**Then** the API SHALL parse the dates correctly
**And** return events within January 2024

#### Scenario: Accept epoch milliseconds
**Given** an authenticated user
**When** the client sends `from=1704067200000&to=1706745599000` (January 2024 in milliseconds)
**Then** the API SHALL parse the dates correctly
**And** return events within January 2024

### Requirement: Optional Filtering Parameters
The endpoint SHALL support optional filtering by event type and completion status.

#### Scenario: Filter by event type
**Given** an authenticated user
**When** the client includes `eventType=10` (followup) in the query parameters
**Then** the API SHALL return only followup entries within the date range
**And** exclude respite (20) and event (30) types

#### Scenario: Filter by completion status
**Given** an authenticated user
**When** the client includes `status=0` (open) in the query parameters
**Then** the API SHALL return only open (not done) entries
**And** exclude completed entries

#### Scenario: Combine multiple filters
**Given** an authenticated user
**When** the client sends `from=2024-01-01&to=2024-01-31&eventType=30&status=0`
**Then** the API SHALL return only open events (not followups or respites) in January 2024

### Requirement: Response Format
The endpoint SHALL return calendar entries using the existing RestfulDueDateV6 POJO format.

#### Scenario: Response includes all event fields
**Given** a successful query
**When** the API returns calendar entries
**Then** each entry SHALL be formatted as RestfulDueDateV6 object including:
- Event ID
- Summary
- Description
- Location
- Begin date/time
- End date/time
- Event type (followup, respite, event)
- Completion status (done flag)
- Assignee
- Case ID
- All other fields defined in RestfulDueDateV6

### Requirement: Security and Authorization
The endpoint SHALL enforce case-level access controls consistent with existing calendar operations.

#### Scenario: User receives only accessible events
**Given** a user with access to cases A and B but not case C
**When** the user queries a date range containing events from all three cases
**Then** the API SHALL return events from cases A and B only
**And** SHALL NOT return events from case C
**And** SHALL NOT indicate the existence of case C events

#### Scenario: Unauthorized access
**Given** an unauthenticated request
**When** the client attempts to access the endpoint without credentials
**Then** the API SHALL return status 401 Unauthorized

### Requirement: Default Behavior
The endpoint SHALL provide sensible defaults when optional parameters are omitted.

#### Scenario: Default status filter
**Given** the `status` parameter is omitted
**When** the client queries a date range
**Then** the API SHALL return events with any status (both open and done)

#### Scenario: Default event type filter
**Given** the `eventType` parameter is omitted
**When** the client queries a date range
**Then** the API SHALL return events of all types (followup, respite, and event)

#### Scenario: Limit protection
**Given** a date range query that could return an excessive number of results
**When** the query is executed
**Then** the API SHALL apply a reasonable limit (default: 5000 entries)
**And** SHALL return the results ordered by begin date ascending

### Requirement: Calendar Entry Creator Field

The REST representation of a calendar entry (`RestfulDueDateV6`) SHALL include a `createdBy`
field identifying the user who created the entry. The field SHALL be read-only and
server-authoritative: it is populated from the persisted creator on outbound responses and
SHALL NOT be settable by REST clients. On creation, the server SHALL record the authenticated
caller as the creator regardless of any `createdBy` value supplied in the request body.

#### Scenario: Creator returned in response

- **WHEN** a REST client retrieves a calendar entry as `RestfulDueDateV6`
- **THEN** the response includes a `createdBy` field holding the creator's principal id
  (empty or absent when the entry predates creator tracking)

#### Scenario: Creator is not client-settable

- **WHEN** a REST client creates a calendar entry and supplies a `createdBy` value in the
  request
- **THEN** the supplied value is ignored
- **AND** the entry's creator is recorded as the authenticated caller

#### Scenario: Older POJO versions unchanged

- **WHEN** a REST client uses the v1 or v4 calendar representation
- **THEN** those representations are unchanged and do not include the `createdBy` field

### Requirement: Linked Documents in Calendar Events
The v8 calendar events response SHALL include, for each event, a `documents` array with the id and name of each linked document that is not in the recycle bin. Earlier API versions SHALL remain unchanged.

#### Scenario: Event list contains linked documents
- **WHEN** a client requests `GET /v8/calendar/events` for a range containing an event with two linked documents
- **THEN** that event's JSON contains a `documents` array with two objects, each carrying `id` and `name`

#### Scenario: Event without links
- **WHEN** an event has no visible links
- **THEN** its `documents` array is empty

#### Scenario: Older API versions unaffected
- **WHEN** a client calls an earlier calendar or due-date endpoint (v1–v7)
- **THEN** the response format is unchanged

### Requirement: Calendar Event Document Link Endpoints
The REST API SHALL provide `GET /v8/calendar/events/{id}/documents` to list the linked documents of an event (id, name, folder, linked by, linked date) and `PUT /v8/calendar/events/{id}/documents` to replace the event's link set with a given list of document ids. The endpoints SHALL apply the same authorization, same-case and recycle-bin rules as the desktop client.

#### Scenario: List linked documents
- **WHEN** an authenticated client calls `GET /v8/calendar/events/{id}/documents` for an event it may view
- **THEN** it receives the linked documents that are not in the recycle bin

#### Scenario: Replace links
- **WHEN** a client calls `PUT /v8/calendar/events/{id}/documents` with two document ids of the event's case
- **THEN** the event is linked to exactly these two documents afterwards

#### Scenario: Clear links
- **WHEN** a client sends an empty list
- **THEN** all links of the event are removed and the event is unchanged otherwise

#### Scenario: Document of another case
- **WHEN** the list contains the id of a document of another case
- **THEN** the request fails with status 400 and no link is changed

#### Scenario: Unknown event or no access
- **WHEN** the event does not exist or the caller may not see its case
- **THEN** the request fails with status 404 or 403 respectively

### Requirement: Calendar Document Links of a Case
The REST API SHALL provide `GET /v8/cases/{id}/calendar-document-links`, which returns the visible links of all calendar entries of a case in one response, grouped by event id. Clients that load a case's entries through earlier API versions can then show the links without one request per entry.

#### Scenario: Links of a case
- **WHEN** an authenticated client calls `GET /v8/cases/{id}/calendar-document-links` for a case with three entries, two of them with links
- **THEN** the response contains the two event ids, each with its linked document ids and names

#### Scenario: No access to the case
- **WHEN** the caller may not see the case
- **THEN** the request fails with status 403

