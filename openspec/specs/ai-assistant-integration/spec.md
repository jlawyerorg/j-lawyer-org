# ai-assistant-integration Specification

## Purpose
TBD - created by archiving change update-ingo-api-v2. Update Purpose after archive.
## Requirements
### Requirement: v2 Type-Specific Request Submission
The system SHALL submit AI requests to type-specific v2 endpoints (`/v2/{requestType}` for synchronous, `/v2/{requestType}-async` for asynchronous) instead of the single v1 endpoint (`/v1/request-submit`).

The v2 request body SHALL contain `actionId` (referencing a preconfigured server-side action) and optionally `model` (to override the action's default model), along with `prompt`, `inputData`, `parameterData`, `configurationData`, and `messages`.

The request body SHALL be constructed using `JsonObject`/`JsonArray` from json-simple (already on classpath) instead of manual `StringBuilder` string concatenation, to ensure correct escaping and maintainability.

#### Scenario: Synchronous summarize request
- **WHEN** the user triggers a summarize action
- **THEN** the client SHALL POST to `/v2/summarize` with `actionId` and input data
- **AND** receive an `AiRequestStatus` response with status `FINISHED` and nested `AiResponse`

#### Scenario: Asynchronous chat request
- **WHEN** the user triggers a chat action that is marked as `asyncRecommended`
- **THEN** the client SHALL POST to `/v2/chat-async` with `actionId`, messages, and optional model override
- **AND** receive an `AiRequestStatus` response with status `EXECUTING` and a `requestId` for polling

### Requirement: v2 Action Discovery
The system SHALL discover available AI actions by calling `GET /v2/actions` instead of `GET /v1/capabilities`. Each action SHALL be mapped to an `AiCapability` object, populating the new `actionId`, `asyncRecommended`, and `modelRef` fields.

#### Scenario: Populate assistant menu from v2 actions
- **WHEN** the client initializes the assistant menu
- **THEN** it SHALL call `GET /v2/actions` and parse the response into `AiCapability` objects
- **AND** populate the UI menu with available actions grouped by request type

### Requirement: v2 Model Discovery
The system SHALL provide a method to discover available AI models by calling `GET /v2/models`. The response SHALL be parsed into `AiModel` objects containing provider information, supported request types, and configuration metadata.

#### Scenario: Retrieve available models
- **WHEN** the client queries for available models
- **THEN** it SHALL call `GET /v2/models`
- **AND** return a list of `AiModel` objects with name, description, provider, supportedRequestTypes, and local flag

### Requirement: v2 Request Status Polling
The system SHALL poll for async request status using `GET /v2/request-status/{requestId}` instead of `GET /v1/request-status/{requestId}`.

#### Scenario: Poll for completed async request
- **WHEN** the client polls for a previously submitted async request
- **THEN** it SHALL call `GET /v2/request-status/{requestId}`
- **AND** parse the `AiResponse` with status, outputData, and executionMillis

### Requirement: AI Agent Role Authorization
The system SHALL enforce a dedicated `aiAgentRole` permission for all AI tool access. Only users who have been granted this role in `security_roles` SHALL be able to discover or execute AI tools via ToolRegistry.

#### Scenario: User with aiAgentRole accesses tools
- **WHEN** a user with the `aiAgentRole` role requests tool definitions or executes a tool
- **THEN** the system SHALL return the full tool list and execute tools as before

#### Scenario: User without aiAgentRole is denied tool access
- **WHEN** a user without the `aiAgentRole` role requests tool definitions
- **THEN** the system SHALL return an empty tool list
- **AND** any attempt to execute a tool SHALL return an error response

#### Scenario: Assistant panels show permission denied for unauthorized user
- **WHEN** a user without the `aiAgentRole` role opens the `AssistantChatPanel` or `AssistantGenericPanel`
- **THEN** the system SHALL display a red-colored text indicating that permissions for executing AI agents are missing
- **AND** the default "Ingo erledigt Routinearbeiten" placeholder SHALL NOT be shown

#### Scenario: Assistant panels show normal placeholder for authorized user
- **WHEN** a user with the `aiAgentRole` role opens the `AssistantChatPanel` or `AssistantGenericPanel`
- **THEN** the system SHALL display the standard "Ingo erledigt Routinearbeiten" placeholder text

### Requirement: AI Agent Role Default Assignment
The system SHALL grant the `aiAgentRole` to all existing users via a Flyway database migration, so that the role is enabled by default and must be explicitly revoked by an administrator.

#### Scenario: Migration grants role to existing users
- **WHEN** the Flyway migration V3_5_0_15 is applied
- **THEN** every user present in `security_roles` SHALL receive an `aiAgentRole` entry with `roleGroup` = `Roles`

### Requirement: AI Agent Role Administration
The system SHALL allow administrators to manage the `aiAgentRole` via the existing `chkIntegrationsIngo` checkbox in the User Administration Dialog. The role SHALL be persisted to and loaded from the `security_roles` table following the same pattern as all other roles.

#### Scenario: Administrator grants AI agent role
- **WHEN** an administrator selects the `chkIntegrationsIngo` checkbox and saves the user
- **THEN** the system SHALL persist an `aiAgentRole` entry in `security_roles` for that user

#### Scenario: Administrator revokes AI agent role
- **WHEN** an administrator deselects the `chkIntegrationsIngo` checkbox and saves the user
- **THEN** the system SHALL remove the `aiAgentRole` entry from `security_roles` for that user

#### Scenario: Loading user roles reflects AI agent role state
- **WHEN** a user's roles are loaded into the User Administration Dialog
- **THEN** the `chkIntegrationsIngo` checkbox SHALL be selected if the user has `aiAgentRole`, and deselected otherwise

### Requirement: E-Mail Mailbox Tools
The client-side `ToolRegistry` SHALL provide read-only tools that let the AI assistant list the user's e-mail mailboxes, search them, list their newest messages, and read a single message. The tools SHALL resolve mailboxes exclusively through the mailbox list of the logged-in user, so that the per-user mailbox ACL is enforced without a separate permission check. They SHALL be registered with risk level `RISK_LOW` and therefore SHALL NOT require an approval dialog, consistent with all other read-only tools.

#### Scenario: List accessible mailboxes
- **WHEN** the LLM calls `list_mailboxes`
- **THEN** the client SHALL return the id, display name and e-mail address of every mailbox the logged-in user has access to
- **AND** an empty list SHALL be returned as an empty result, not as an error

#### Scenario: Search the inbox of all accessible mailboxes
- **WHEN** the LLM calls `search_emails` with a search term and no `mailboxId`, `folder` or `scope`
- **THEN** the client SHALL search the inbox of every accessible mailbox for the term in subject, sender, recipients and body
- **AND** return hit metadata (mailbox, folder, message reference, subject, sender, recipients, date, read flag, attachment flag) without message bodies
- **AND** sort the hits by date descending and cap them at 50, setting `truncated` when more hits exist

#### Scenario: List the newest messages without a search term
- **WHEN** the LLM calls `search_emails` without `query` or with a blank `query`
- **THEN** the client SHALL NOT reject the call
- **AND** SHALL return the newest messages of the selected folders, sorted by date descending and capped by `maxResults` (at most 50)
- **AND** the tool description SHALL state that `query` can be omitted to list the newest messages

#### Scenario: Restrict the search to a date range
- **WHEN** the LLM calls `search_emails` with `fromDate` and/or `toDate` in the format `yyyy-MM-dd`
- **THEN** only messages dated from `fromDate` 00:00 up to and including `toDate` 23:59:59 SHALL be returned, with or without a search term
- **AND** messages dated on `fromDate` itself SHALL be included for every mailbox backend
- **AND** messages without a date SHALL be excluded
- **AND** a `toDate` before `fromDate` SHALL be rejected with an error
- **AND** the tool description SHALL explain how to express a calendar range, e.g. a whole month

#### Scenario: Date range in the past is reached by paging
- **WHEN** the newest messages of a folder are all newer than `toDate`
- **THEN** the client SHALL page backwards through the folder until `maxResults` matching messages were collected, a page contains messages older than `fromDate`, the folder is exhausted, or 10 pages of 50 messages were read
- **AND** `scanLimitReached` SHALL be set when the page cap ended the paging
- **AND** when the backend returns the same messages again instead of the next page, paging SHALL stop and a warning SHALL be added

#### Scenario: Search terms are matched literally
- **WHEN** the LLM calls `search_emails` with a search term
- **THEN** the search term SHALL be matched as a literal, case-insensitive substring, because the IMAP backend passes it unchanged into `SubjectTerm`, `FromStringTerm`, `RecipientStringTerm` and `BodyTerm`
- **AND** the tool description SHALL state that boolean operators, quotes and wildcards are not supported and would be searched for literally
- **AND** the tool description SHALL instruct the model to issue one call per synonym or word variant instead of combining them into one term

#### Scenario: Search a named folder or all folders
- **WHEN** the LLM calls `search_emails` with `folder` set to a folder display name
- **THEN** only folders with that display name SHALL be searched
- **AND** when `scope` is set to `all` instead, all folders except trash SHALL be searched, capped at 15 folders per mailbox
- **AND** the inbox and the sent folder SHALL be searched first, so that the folder cap never drops them regardless of the order the mail server lists folders in
- **AND** `foldersTruncated` SHALL be set when the cap was applied

#### Scenario: A mailbox or folder cannot be reached
- **WHEN** listing folders or searching a folder fails for one mailbox
- **THEN** the search SHALL continue with the remaining mailboxes and folders
- **AND** the failure SHALL be reported in a `warnings` array in the result

#### Scenario: Read a single message
- **WHEN** the LLM calls `get_email` with a mailbox id and a message reference obtained from `search_emails`
- **THEN** the client SHALL return the message including its body and attachment metadata
- **AND** an HTML body SHALL be converted to plain text
- **AND** the body SHALL be capped at 30000 characters, setting `truncated` when it was shortened
- **AND** attachment contents SHALL NOT be loaded

#### Scenario: Mailbox is not accessible to the user
- **WHEN** the LLM calls `search_emails` or `get_email` with a `mailboxId` the logged-in user has no access to
- **THEN** the client SHALL return an error stating that the mailbox was not found or is not accessible
- **AND** SHALL NOT contact the mailbox

### Requirement: File E-Mail Into Case Tool
The client-side `ToolRegistry` SHALL provide a writing tool that stores a mailbox message as an `.eml` document in a case. It SHALL be registered with risk level `RISK_MEDIUM` and therefore SHALL require user approval. The mailbox SHALL be resolved through the mailbox list of the logged-in user, so that the per-user mailbox ACL applies as it does for the read-only e-mail tools.

#### Scenario: File a message into a case
- **WHEN** the LLM calls `save_email_to_case` with a mailbox id, a message reference and a case id
- **THEN** the client SHALL retrieve the message as `.eml` and store it as a document in that case
- **AND** publish a document-added event so the open case refreshes without user interaction
- **AND** return the new document id together with its name, so that the chat panel offers an "open document" button

#### Scenario: Document name follows the configured template
- **WHEN** a message is filed and a default document name template is configured
- **THEN** the name SHALL be built from the subject with an `.eml` extension and then run through that template including placeholder replacement, matching the manual filing dialog
- **AND** when no template is configured, the sanitized subject SHALL be used
- **AND** when the message has no subject, `E-Mail ohne Betreff` SHALL be used
- **AND** the resulting name SHALL be capped at 250 characters while keeping the `.eml` extension

#### Scenario: A document of that name already exists
- **WHEN** the target case already contains a document with the computed name
- **THEN** the client SHALL append ` (2)` through ` (5)` until the name is free
- **AND** report an error naming the conflict if all attempts are taken
- **AND** report a readable error instead of a raw exception when the name is taken by a document in the recycle bin, which the existence check does not cover

#### Scenario: Optional folder and tags
- **WHEN** the call carries a folder id
- **THEN** the stored document SHALL be moved into that folder, otherwise it stays in the case root
- **AND** when the call carries a comma-separated tag list, every tag SHALL be validated against the configured document tags before the document is written, and an invalid tag SHALL abort the call without storing anything

#### Scenario: Case or mailbox not usable
- **WHEN** the case does not exist, is archived, or the mailbox is not accessible to the logged-in user
- **THEN** the client SHALL return an error explaining which precondition failed
- **AND** SHALL NOT store a document

### Requirement: Mail Context For The Assistant Chat
When an assistant chat is started from an opened e-mail, the client SHALL pass the message header data as part of the chat context, and for server-based mailboxes SHALL include the mailbox id and the message reference. Without those identifiers the assistant cannot address the opened message with its e-mail tools. AI actions other than chat SHALL keep receiving the plain message text.

#### Scenario: Chat started from an opened message
- **WHEN** the user starts a chat action from an opened e-mail
- **THEN** the chat context SHALL contain sender, recipients, copy recipients, date, subject and attachment names
- **AND** for a server-based mailbox it SHALL also contain the mailbox id and the message reference, labelled so that they map onto the `mailboxId` and `messageRef` tool parameters
- **AND** the assistant SHALL be able to file that message into a case without searching for it again

#### Scenario: Non-chat AI action from an opened message
- **WHEN** the user starts a translate, summarize, explain or generate action from an opened e-mail
- **THEN** the input SHALL remain the selected text or message body without the header block

### Requirement: Custom Prompt Submenu Label

A custom assistant prompt (`AssistantPrompt`) SHALL carry an optional free-text submenu label
in the column `sub_menu` (VARCHAR(250)). An empty or absent label SHALL place the prompt on
the top level of every assistant menu, which is the behaviour of all prompts existing before
this change.

A label MAY list several submenu names separated by semicolons. Each segment SHALL be trimmed,
empty segments SHALL be discarded, and duplicate segments within one label SHALL be collapsed.
The label SHALL NOT express nesting — exactly one level of submenu is supported.

#### Scenario: Prompt without a label stays on the top level

- **WHEN** a prompt has no submenu label
- **THEN** it SHALL appear as a direct entry of the assistant menu, as before

#### Scenario: Prompt with one label moves into a submenu

- **GIVEN** a prompt whose submenu label is `Klage`
- **WHEN** an assistant menu containing that prompt is built
- **THEN** the menu SHALL contain a submenu named `Klage`
- **AND** the prompt SHALL appear inside that submenu and not on the top level

#### Scenario: Prompt with several labels appears in each submenu

- **GIVEN** a prompt whose submenu label is `Klage;Vorlagen`
- **WHEN** an assistant menu containing that prompt is built
- **THEN** the prompt SHALL be offered in both the `Klage` and the `Vorlagen` submenu
- **AND** invoking it from either submenu SHALL run the same prompt

### Requirement: Assistant Menu Structuring

Every menu that offers assistant prompts SHALL evaluate the submenu labels — the capability
menus built by `AssistantAccess.populateMenu(...)` as well as the prompt pickers of the chat
and generate dialogs.

Within a menu, entries without a label SHALL be listed before the submenus, and submenus SHALL
be ordered alphabetically, case-insensitively.

A menu SHALL contain at most one submenu per label. Because callers populate a single menu
repeatedly — once per request type, with separators in between — a submenu created by an
earlier population SHALL be reused by later ones rather than created a second time.

#### Scenario: Labels shared across request types collapse into one submenu

- **GIVEN** a `generate` prompt and a `summarize` prompt both labelled `Vorlagen`
- **AND** a menu that is populated once for `generate` and once for `summarize`
- **WHEN** the menu is built
- **THEN** it SHALL contain exactly one `Vorlagen` submenu
- **AND** that submenu SHALL contain both prompts

#### Scenario: Plain entries precede submenus

- **GIVEN** a menu holding both unlabelled prompts and labelled prompts
- **WHEN** the menu is built
- **THEN** the unlabelled entries SHALL appear above the submenus of their section

### Requirement: Submenu Label Editing

The custom prompt editor SHALL offer the submenu label in an editable combo box. The combo box
SHALL be prefilled with the distinct labels stored on the existing prompts exactly as stored —
including combined values such as `Klage;Vorlagen` — sorted alphabetically and preceded by an
empty entry. The user SHALL be able to type a label that does not exist yet.

The label SHALL be preserved when a prompt is duplicated and SHALL be carried by the prompt's
JSON export and import.

#### Scenario: Combo box lists labels in use

- **GIVEN** stored prompts with the labels `Klage;Vorlagen`, `Mandant` and `Vorlagen`
- **WHEN** the prompt editor is opened
- **THEN** the combo box SHALL offer an empty entry followed by `Klage;Vorlagen`, `Mandant`
  and `Vorlagen`

#### Scenario: New label is accepted and offered afterwards

- **WHEN** the user types a label that no prompt uses yet and saves the prompt
- **THEN** the label SHALL be stored with the prompt
- **AND** the combo box SHALL offer it from then on

#### Scenario: Duplicating a prompt keeps its label

- **WHEN** a prompt carrying a submenu label is duplicated
- **THEN** the copy SHALL carry the same label

### Requirement: Case Link and Contact Relationship Tools
The client-side `ToolRegistry` SHALL provide read-only tools that let the AI assistant read and analyse case links and contact relationships: `get_case_links`, `get_contact_relations`, `get_cases_for_contact`, `get_case_network`, `get_contact_network`, `find_party_connections` and `find_connection`. They SHALL be registered with risk level `RISK_LOW` and therefore SHALL NOT require an approval dialog. They SHALL only use existing server reads that apply the caller's permissions, so that a case the user may not see is never disclosed.

#### Scenario: Read the links of a case
- **WHEN** the LLM calls `get_case_links` with a case id
- **THEN** the client SHALL return every link of the case oriented towards the other case, with link id, description, the other case's id, file number, name, reason and archived flag, and creation date and user

#### Scenario: Read the relationships of a contact
- **WHEN** the LLM calls `get_contact_relations` with a contact id
- **THEN** the client SHALL return every relationship with the label as seen from the given contact, the type name, the symmetric flag, the note and the other contact's id, display name, company and city

#### Scenario: Read the cases of a contact
- **WHEN** the LLM calls `get_cases_for_contact` with a contact id
- **THEN** the client SHALL return every case the contact is a party in, with the party type and the party's reference
- **AND** archived cases SHALL be omitted when `includeArchived` is false

#### Scenario: Restricted cases stay hidden
- **WHEN** a linked case or a case a contact is involved in belongs to a group the user is not a member of
- **THEN** that case SHALL NOT appear in the result of any of these tools, including connection paths

#### Scenario: Case network
- **WHEN** the LLM calls `get_case_network` with a case id and a depth between 1 and 3
- **THEN** the client SHALL return every case reachable over case links within that depth, each with its depth and the case and link description it was reached through
- **AND** SHALL list the contacts that are a party in more than one of these cases together with their role per case

#### Scenario: Contact network
- **WHEN** the LLM calls `get_contact_network` with a contact id and a depth between 1 and 2
- **THEN** the client SHALL return the contacts reachable over relationships within that depth and the relationships between them
- **AND** SHALL add each contact's cases with role when `includeCases` is true

#### Scenario: Party connections of a case
- **WHEN** the LLM calls `find_party_connections` with a case id
- **THEN** the client SHALL return, for every party of the case, the other cases the same contact is a party in with its role there, flagging `roleDiffers` when that role differs from the role in the given case
- **AND** SHALL return the directly related contacts of every party that are a party in other cases or in the given case
- **AND** the tool description SHALL state that the result is a hint and not a complete conflict-of-interest check

#### Scenario: Connection between two contacts
- **WHEN** the LLM calls `find_connection` with two contact ids and a depth between 1 and 4
- **THEN** the client SHALL search a shortest path over relationships, case involvements and case links and return it as a list of readable statements
- **AND** SHALL return `found: false` when no path exists within the depth

#### Scenario: Bounded traversal
- **WHEN** an analysis tool would exceed 60 server calls or 100 nodes
- **THEN** the client SHALL stop the traversal, return what it found and set `truncated` with a reason
- **AND** a contact that is a party in more than 25 cases SHALL NOT be expanded over its cases, except as the start or target of `find_connection`, and SHALL be marked as `hub`

### Requirement: Send E-Mail Tool
The client-side `ToolRegistry` SHALL provide `send_email`, a writing tool that sends a new e-mail
from one of the user's mailboxes and, when a case id is given, files the sent message as an `.eml`
document in that case. It SHALL be registered with risk level `RISK_MEDIUM` and therefore SHALL
require user approval; the approval dialog shows the arguments, so the user sees recipients,
subject and text before anything is sent. The mailbox SHALL be resolved through the mailbox list of
the logged-in user, as for the other e-mail tools. The tool SHALL send through
`EmailServiceRemote.sendMailReturningEml` and file the message it returns.

Parameters: `mailboxId`, `to`, `subject` and `body` are required; `cc`, `bcc`, `html`,
`useSignature`, `attachmentDocumentIds`, `caseId`, `folderId`, `tags`, `keywords` and
`saveDraftOnly` are optional.

#### Scenario: Save as draft only
- **WHEN** the LLM calls `send_email` with `saveDraftOnly: true` and a case id
- **THEN** the client SHALL NOT send the message; it SHALL build it through
  `EmailServiceRemote.buildMailAsEml` (same structure as a sent message, header `X-Unsent: 1`) and
  store it in the case under the name `ENTWURF - <yyyy-MM-dd HH:mm:ss> - <Betreff>.eml`, the naming
  of the send dialog's auto-saved drafts, so that "edit draft" continues on that document
- **AND** the document SHALL carry the tag `Entwurf` in addition to the optional tags, and the
  optional folder and keywords SHALL be applied
- **AND** the case history SHALL record "E-Mail-Entwurf gespeichert an <Empfänger>: <Betreff>"
- **AND** attachment documents SHALL NOT be marked as sent
- **AND** the result SHALL carry `sent: false`, `draft: true`, `savedToCase: true` and the document

#### Scenario: Draft without a case
- **WHEN** `saveDraftOnly` is `true` and no case id is given
- **THEN** the client SHALL return an error and neither send nor store anything

#### Scenario: Send without filing
- **WHEN** the LLM calls `send_email` with a mailbox id, recipients, subject and body and no case id
- **THEN** the client SHALL send the message from that mailbox
- **AND** return `sent: true` with the recipients and subject

#### Scenario: Send and file into a case
- **WHEN** the call carries a case id
- **THEN** the client SHALL send the message and store the returned `.eml` in that case, named like
  `save_email_to_case` names a message, including the name clash suffix
- **AND** the document SHALL carry the subject as title, the sending time as received date and the
  first recipient as outgoing correspondent, resolved to a contact where possible, with the number
  of further recipients
- **AND** the optional folder, tags and keywords SHALL be applied
- **AND** the case history SHALL record "E-Mail gesendet an <Empfänger>: <Betreff>"
- **AND** a document-added event SHALL be published

#### Scenario: Signature and format
- **WHEN** `useSignature` is not `false`
- **THEN** the mailbox signature SHALL be appended - the HTML signature when `html` is `true`, the
  text signature otherwise
- **AND** the message SHALL be sent as `text/html` when `html` is `true`, as `text/plain` otherwise

#### Scenario: Case documents as attachments
- **WHEN** the call carries `attachmentDocumentIds`
- **THEN** the content of those documents SHALL be attached under their file names
- **AND** documents without a correspondent SHALL be marked as sent to the first recipient, as the
  send dialog does

#### Scenario: Everything checked before sending
- **WHEN** the mailbox is not accessible, an address is invalid, there are more than 20 recipients
  in total, an attachment is unknown or the attachments exceed 20 MB together, or - with a case id -
  the case does not exist or is archived, or a folder or tag is invalid, or folder, tags or
  keywords are given without a case id
- **THEN** the client SHALL return an error naming the problem
- **AND** SHALL NOT send anything and SHALL NOT store anything

#### Scenario: Sent but not filed
- **WHEN** the message was sent and storing it in the case fails
- **THEN** the client SHALL return `sent: true`, `savedToCase: false` and the reason
- **AND** SHALL NOT report the call as failed, so that the LLM does not send the message again

#### Scenario: Approval denied
- **WHEN** the user denies the tool call in the approval dialog
- **THEN** nothing SHALL be sent or stored

### Requirement: Mailbox Folder Tools
The assistant SHALL offer tools to list the folders of an accessible e-mail mailbox and of the
user's beA postboxes, and to move an e-mail or a beA message into another folder of the same
mailbox. The target folder SHALL be given by id, or by name as a direct subfolder of a parent folder
(default: the inbox); a missing folder SHALL only be created on request. Only mailboxes the user may
access and beA postboxes of the user's own certificate SHALL be used.

#### Scenario: Move an e-mail into a new subfolder
- **WHEN** the assistant moves an e-mail with folderName "Erledigt" and createIfMissing=true and the inbox has no such subfolder
- **THEN** the subfolder SHALL be created below the inbox and the e-mail moved into it
- **AND** the result SHALL state that the previous message reference is no longer valid

#### Scenario: Unknown folder without creation
- **WHEN** the named subfolder does not exist and createIfMissing is not true
- **THEN** nothing SHALL be moved and an error SHALL explain how to create the folder

### Requirement: beA Message Tools
The assistant SHALL offer tools to search the user's beA postboxes (inbox by default, by received
date, sender and read status), to read a beA message without attachment content, and to file a beA
message into a case as a .bea file the same way the beA inbox does: with the signature check
report, the subject as title, the reception time as date and the sender (incoming) or first
recipient (outgoing) as correspondent. Attachments MAY additionally be stored as documents of their
own, linked to the message.

#### Scenario: File a beA message with attachments
- **WHEN** the assistant files a beA message with saveAttachments=true
- **THEN** the case SHALL contain the .bea document and each non-technical attachment as its attachment

### Requirement: Scan Folder Tools
The assistant SHALL offer tools to list the files of the central scan folder with their text
recognition status, to read the text of a scan, to file a scan into a case (optionally deleting it
from the scan folder afterwards) and to delete a scan. Deleting a scan SHALL need the user's
approval in the chat; a scheduled prompt SHALL only delete scans if its owner allowed the tool.

#### Scenario: File and remove a scan
- **WHEN** the assistant files a scan into a case with deleteScan=true
- **THEN** the scan SHALL be stored as a document of the case and removed from the scan folder

### Requirement: Tool Parity For Scheduled Prompts
The mailbox folder, beA and scan tools SHALL be available both in the interactive chat and in
scheduled prompts, with identical names and parameters. In the chat they SHALL be loaded on demand
in the tool groups mail, bea and scans.

#### Scenario: Event trigger context
- **WHEN** a scheduled prompt runs for a new e-mail, beA message or scan
- **THEN** its context SHALL name the ids and the tools that work with them

### Requirement: Tool Calling Support
The system SHALL support LLM tool calling within AI assistant conversations. Tool definitions are owned by the j-lawyer client and sent to j-lawyer-ai as part of the request. j-lawyer-ai SHALL forward tool definitions to the LLM provider in the provider-specific format. When the LLM responds with a tool call, j-lawyer-ai SHALL NOT execute it but instead return the tool call request to the client with status `TOOL_CALL_PENDING`.

The client SHALL display the requested tool call to the user for approval. If approved, the client SHALL execute the tool via existing EJB services and send the result back to j-lawyer-ai as a follow-up request with a tool-role message. The loop SHALL continue until the LLM produces a final text response.

#### Scenario: LLM calls a single tool during chat
- **WHEN** a user sends a chat message and the model supports tools
- **THEN** the client SHALL include tool definitions from the `ToolRegistry` in the request
- **AND** j-lawyer-ai SHALL forward them to the LLM
- **AND** if the LLM responds with a tool call, j-lawyer-ai SHALL return status `TOOL_CALL_PENDING` with the requested `toolCalls` and the current conversation `messages`
- **AND** the client SHALL display the tool call to the user for approval
- **AND** if approved, the client SHALL execute the tool via EJB and send a follow-up request with the tool result
- **AND** j-lawyer-ai SHALL feed the tool result to the LLM and return the final text response

#### Scenario: User denies a tool call
- **WHEN** the client displays a tool call and the user denies it
- **THEN** the client SHALL send a follow-up request with a tool-role message indicating denial
- **AND** the LLM SHALL produce an answer without the tool result

#### Scenario: LLM calls multiple tools in sequence
- **WHEN** the LLM responds with a tool call and, after receiving the result, responds with another tool call
- **THEN** the client SHALL repeat the approval/execution loop for each tool call
- **AND** continue until the LLM produces a final text response

#### Scenario: LLM requests multiple tool calls in a single response
- **WHEN** the LLM responds with multiple tool calls in a single response (parallel tool calls)
- **THEN** j-lawyer-ai SHALL return all tool calls in the `toolCalls` list
- **AND** the client SHALL present each tool call for approval one by one
- **AND** send all tool results (approved or denied) back in a single follow-up request

#### Scenario: Model does not support tools
- **WHEN** the selected model has `supportsTools == false`
- **THEN** the client SHALL NOT include tool definitions in the request
- **AND** the request SHALL be processed as a standard chat without tool calling

### Requirement: Client-Side Tool Registry
The client SHALL maintain a central `ToolRegistry` that defines all available tools with their metadata (id, description, parameters) and execution logic. Each tool implementation SHALL dispatch to one or more EJB service methods via `JLawyerServiceLocator` and return the result as a JSON string.

#### Scenario: ToolRegistry provides definitions for request
- **WHEN** the client prepares a chat request for a model that supports tools
- **THEN** it SHALL call `ToolRegistry.getToolDefinitions()` to obtain the list of `ToolDefinition` DTOs
- **AND** include them in the request sent to j-lawyer-ai

#### Scenario: ToolRegistry executes a tool via EJB
- **WHEN** the user approves a tool call
- **THEN** the client SHALL call `ToolRegistry.execute(toolId, argumentsJson)`
- **AND** the registry SHALL dispatch to the appropriate EJB service methods
- **AND** a single tool execution MAY call multiple EJB methods across different services
- **AND** the combined result SHALL be serialized to JSON

#### Scenario: Tool execution fails with an exception
- **WHEN** an EJB call throws an exception during tool execution
- **THEN** the client SHALL catch the error
- **AND** send the error message as the tool result (role `tool`, content describing the error)
- **AND** the LLM SHALL receive the error and produce a response that accounts for the failure

### Requirement: Tool Definitions Sent by Client
j-lawyer-ai SHALL accept an optional `tools` array in the v2 request body containing generic tool definitions (id, description, parameters). j-lawyer-ai SHALL NOT define or hardcode any tools. The tool definitions SHALL be mapped to the provider-specific format by each LLM processor.

#### Scenario: j-lawyer-ai receives and forwards tools
- **WHEN** j-lawyer-ai receives a v2 request with a `tools` array
- **THEN** it SHALL map the tool definitions to the LLM provider's format (Anthropic `input_schema`, OpenAI `function.parameters`, Gemini `function_declarations`)
- **AND** include them in the API call to the LLM

#### Scenario: Request without tools
- **WHEN** j-lawyer-ai receives a v2 request without a `tools` array
- **THEN** it SHALL process the request exactly as before, with no tool calling behavior

### Requirement: Forced Synchronous Execution for Tool Requests
When a request contains tools, j-lawyer-ai SHALL process it synchronously regardless of the action's `async-recommended` setting. The client drives the tool calling loop with multiple synchronous round trips.

#### Scenario: Async override for tool requests
- **WHEN** a request contains a non-empty `tools` array and the action has `async-recommended="true"`
- **THEN** j-lawyer-ai SHALL ignore the async recommendation and process the request synchronously

### Requirement: Tool Call User Approval
The client SHALL display each tool call to the user before execution, showing the tool name and its arguments. The user SHALL have four approval options: Allow, Deny, Always Allow, and Allow for Session.

#### Scenario: User selects Allow
- **WHEN** the user selects "Allow" for a tool call
- **THEN** the client SHALL execute the tool once
- **AND** no approval preference SHALL be persisted

#### Scenario: User selects Deny
- **WHEN** the user selects "Deny" for a tool call
- **THEN** the client SHALL send a denial message to the LLM
- **AND** no approval preference SHALL be persisted

#### Scenario: User selects Always Allow
- **WHEN** the user selects "Always Allow" for a tool call
- **THEN** the client SHALL execute the tool
- **AND** persist the tool ID as permanently approved via `UserSettings` (key: `assistant.tool.alwaysAllow.<toolId>`)
- **AND** future calls to this tool SHALL be auto-executed without prompting

#### Scenario: User selects Allow for Session
- **WHEN** the user selects "Allow for Session" for a tool call
- **THEN** the client SHALL execute the tool
- **AND** remember the tool ID in memory for the current session
- **AND** future calls to this tool SHALL be auto-executed without prompting until j-lawyer-client terminates

#### Scenario: Previously approved tool is auto-executed
- **WHEN** a tool call arrives for a tool that was previously approved (via "Always Allow" or "Allow for Session")
- **THEN** the client SHALL auto-execute the tool without showing the approval dialog

### Requirement: Tool Call Result Display in Chat
After a tool call is processed (executed, failed, or denied), the client SHALL display a concise status message in the chat conversation history so the user understands what data the LLM based its answer on.

#### Scenario: Successful tool execution displayed in chat
- **WHEN** a tool call is executed successfully
- **THEN** the chat SHALL display a status message showing the tool name, arguments, and a brief summary of the result (e.g. "Aktensuche: 'Müller' — 3 Treffer")

#### Scenario: Failed tool execution displayed in chat
- **WHEN** a tool call execution fails with an error
- **THEN** the chat SHALL display a status message showing the tool name and the error (e.g. "Aktensuche: 'Müller' — Fehler: Verbindung fehlgeschlagen")

#### Scenario: LLM returns text alongside a tool call
- **WHEN** the LLM response contains both text content and a tool call
- **THEN** the client SHALL display the text as a regular assistant message in the chat
- **AND** then show the tool call approval dialog

#### Scenario: Denied tool call displayed in chat
- **WHEN** the user denies a tool call
- **THEN** the chat SHALL display a status message indicating the denial (e.g. "Aktensuche: 'Müller' — abgelehnt")

### Requirement: TOOL_CALL_PENDING Status Propagation
When a tool call is pending, both `AiResponse.status` and `AiRequestStatus.status` SHALL be set to `TOOL_CALL_PENDING`. The `handleSync()` method in `AiRestEndpointV2` SHALL propagate the response status to `AiRequestStatus` instead of hardcoding `"FINISHED"`.

#### Scenario: Status propagation through response chain
- **WHEN** a LLM processor returns an `AiResponse` with status `TOOL_CALL_PENDING`
- **THEN** `AiRestEndpointV2.handleSync()` SHALL set `AiRequestStatus.status` to the value of `AiResponse.status`
- **AND** the client SHALL receive `TOOL_CALL_PENDING` in `AiRequestStatus.status`

### Requirement: Structured Message Content for Tool Calling
The `Message.content` field SHALL remain a `String` but MAY contain a JSON string for structured assistant messages that include tool_use requests. j-lawyer-ai SHALL normalize provider-specific tool_use formats into a provider-agnostic JSON structure stored in `content`. When processing a follow-up request, j-lawyer-ai SHALL reconstruct the provider-specific format from the normalized JSON. The client SHALL pass these messages back unchanged without needing to understand their internal structure.

#### Scenario: Assistant tool_use message round trip
- **WHEN** j-lawyer-ai receives a tool_use response from the LLM
- **THEN** it SHALL normalize it into a JSON structure in `Message.content` (with `type`, optional `text`, and `toolCalls`)
- **AND** include it in `AiResponse.messages`
- **AND** when the client sends the follow-up request with these messages, j-lawyer-ai SHALL reconstruct the provider-specific format before calling the LLM

### Requirement: Tool Calling Restricted to Chat
Tool calling SHALL only be supported for the `chat` request type, which is processed by `AssistantChatPanel`. Other request types (summarize, explain, generate, extract, vision, transcribe, translate) SHALL NOT include tool definitions.

#### Scenario: Non-chat request type ignores tools
- **WHEN** a request uses a non-chat request type
- **THEN** the client SHALL NOT include tool definitions in the request regardless of model capability

### Requirement: Conversation State in Response
When j-lawyer-ai returns a `TOOL_CALL_PENDING` response, it SHALL include the full conversation message history (including the assistant's tool_use message) in `AiResponse.messages`. The client SHALL send this message history back in the follow-up request along with the new tool-role message, since j-lawyer-ai is stateless.

#### Scenario: Stateless round trip
- **WHEN** j-lawyer-ai returns a `TOOL_CALL_PENDING` response
- **THEN** the response SHALL contain a `messages` list with the full conversation so far
- **AND** the client SHALL include these messages plus the tool result message in the follow-up request

### Requirement: Model-Level Tool Support Flag
The `supportsTools` boolean SHALL be a property of the model configuration in `j-lawyer-ai.xml`, exposed via `GET /v2/models` and mapped to `AiModel.supportsTools`. The client SHALL use this flag to decide whether to include tool definitions in requests. The flag SHALL be displayed in `AssistantPromptV2SetupDialog` alongside `deductTokens`.

#### Scenario: Display supportsTools in setup dialog
- **WHEN** the user selects a model in `AssistantPromptV2SetupDialog`
- **THEN** the dialog SHALL display whether the model supports tools (e.g. "unterstützt Werkzeuge" / "keine Werkzeugunterstützung") in the same manner as the `deductTokens` indicator

### Requirement: General Instant Messages From The Assistant
The tool `create_instant_message` SHALL create an instant message (Verfügung) in a case when
`caseId` is given. Without `caseId` it SHALL create a general message without case context. A
`documentId` SHALL only be accepted together with a `caseId` and SHALL belong to that case. The
tool SHALL accept several users to mention, comma separated, in `recipients` in addition to the
single `recipient`. Every mentioned user SHALL be validated against the existing users. The tool
SHALL behave identically on the server and in the desktop client.

#### Scenario: General message without case
- **WHEN** the assistant calls `create_instant_message` with content and recipients but without caseId
- **THEN** a message without case context SHALL be created that mentions every recipient

#### Scenario: Document without case
- **WHEN** the assistant passes a documentId without a caseId
- **THEN** the tool SHALL return an error and create no message

### Requirement: Unbilled Time Entries Filter
The tool `get_open_timesheets` SHALL accept an optional `unbilledOlderThanDays`. When it is given,
the tool SHALL return only open timesheets that have positions without invoice which started more
than that many days ago. For each such timesheet it SHALL also return the number, the sum and the
oldest start date of these positions and the users who recorded them. The tool SHALL behave
identically on the server and in the desktop client.

#### Scenario: Old unbilled entries
- **WHEN** the assistant calls `get_open_timesheets` with `unbilledOlderThanDays=60`
- **THEN** only timesheets with uninvoiced positions started more than 60 days ago SHALL be returned, with count, sum, oldest date and recording users

### Requirement: Claim Ledger Tools
The assistant SHALL offer tools to list the claim ledgers of a case, to read one ledger with its
settings, parties, positions, interest rules, bookings and totals for a key date, to create a
ledger, to add a main or ancillary claim position with an optional interest rule, and to book a
payment. The tools SHALL be grouped in the tool group `claims`, loaded on demand. Amounts, interest,
payment allocation and balances SHALL be computed by the existing claim ledger service, never by
the model, and the tool descriptions SHALL say so. Only ledgers of cases the user may access SHALL
be read or changed. Creating a ledger, adding a position and booking a payment SHALL need the
user's approval in the chat.

#### Scenario: Read the current balance
- **WHEN** the assistant reads a ledger with keyDate 2026-12-31
- **THEN** the result SHALL contain the totals the ledger dialog shows for that date, including the open balance per position and the continuing interest
- **AND** the bookings SHALL be listed newest first and marked truncated if capped

#### Scenario: Ledger omitted for a case with one ledger
- **WHEN** the assistant reads a ledger by caseId without ledgerId and the case has exactly one ledger
- **THEN** that ledger SHALL be returned
- **AND** if the case has several ledgers, an error SHALL list them with their ids

#### Scenario: Create a ledger with a main claim
- **WHEN** the user approves creating a ledger and adding a main claim of 1000.00 EUR with interest of 9 percentage points above the base rate from 2026-04-01
- **THEN** the ledger SHALL contain the position with that interest rule
- **AND** an initial booking SHALL be created exactly as when the position is added in the ledger dialog

#### Scenario: Book a payment
- **WHEN** the user approves booking a payment of 150.00 EUR
- **THEN** the payment SHALL be allocated by the ledger's allocation mode as the desktop client allocates it
- **AND** the result SHALL contain the allocation per position and the new totals

#### Scenario: Payment exceeds the open claim
- **WHEN** the payment is higher than the amount owed
- **THEN** nothing SHALL be booked and the error of the service SHALL be returned

#### Scenario: Scheduled prompt
- **WHEN** a scheduled prompt runs on the server
- **THEN** only the read tools for claim ledgers SHALL be available
- **AND** creating ledgers, adding positions and booking payments SHALL NOT be possible

### Requirement: No Dunning Documents Through The Assistant
The assistant SHALL NOT offer tools that create dunning documents for claim ledgers: no tools for
dunning stages, dunning letters, court dunning procedures, enforcement measures or the claim
statement PDF.

#### Scenario: User asks for a dunning letter
- **WHEN** the user asks the assistant to create a dunning letter for a claim ledger
- **THEN** no claim ledger tool SHALL create, send or file a dunning document

