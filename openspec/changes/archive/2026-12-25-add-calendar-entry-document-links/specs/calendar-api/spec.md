## ADDED Requirements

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
