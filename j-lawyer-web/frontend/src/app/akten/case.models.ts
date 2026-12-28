/**
 * Case domain models, aligned with the j-lawyer REST DTOs actually returned by
 * j-lawyer-io (verified against a live server):
 *  - list:      GET /rest/v1/cases/list/active  -> { id, fileNumber, name, reason, dateChanged }
 *  - detail:    GET /rest/v1/cases/{id}          -> RestfulCaseV1
 *  - parties:   GET /rest/v1/cases/{id}/parties  -> RestfulPartyV1[]
 *  - duedates:  GET /rest/v1/cases/{id}/duedates -> RestfulDueDateV1[]
 *  - documents: GET /rest/v1/cases/{id}/documents
 *  - calendar-entry document links: GET /rest/v8/cases/{id}/calendar-document-links -> { [eventId]: docs[] }
 */

import { LinkedDocument } from '../calendar/calendar.models';

/** Display status derived on the client (the list DTO carries no status). */
export type CaseStatus = 'open' | 'dueToday' | 'closed';

/** List row — the fields the v8 list endpoint provides (richer than v1). */
export interface CaseOverview {
  id: string;
  /** Aktenzeichen */
  fileNumber: string;
  name: string;
  /** Betreff/Grund */
  reason: string;
  /** Rechtsgebiet */
  subjectField: string;
  lawyer: string;
  archived: boolean;
  /** Derived from `archived` (the list has no due-date data, so no dueToday here). */
  status: CaseStatus;
  /** ISO date of last change (sanitized, no [UTC] suffix). */
  lastChanged: string;
}

/** Involved party. `involvementType` is a free German label from the server (e.g. "Mandant"). */
export interface Party {
  id: string;
  involvementType: string;
  /** Resolved contact name; may be empty if the server did not include it. */
  contact: string;
  /** The party's own reference/file mark ("Zeichen"), e.g. their case number; empty when none. */
  reference: string;
  // Editable detail fields (mirroring the desktop InvolvedPartyEntryPanel).
  /** Resolved name of the linked address (read-only display in the editor). */
  contactName: string;
  /** Free-text contact person ("Ansprechpartner"). */
  contactPerson: string;
  custom1: string;
  custom2: string;
  custom3: string;
  /** Id of the linked address/contact (round-tripped on update). */
  addressId: string;
  /**
   * The party type's colour as a CSS hex string (e.g. "#c62828"), resolved from the
   * configured party types by matching `involvementType` (= party-type name). Empty when the
   * party type has no colour or could not be matched.
   */
  color: string;
}

/**
 * A contact relationship between two parties of the same case (GET /v8/cases/{id}/party-relations).
 * Not oriented: it carries both ends (address ids) and both labels, because the party list shows
 * it at both parties — `labelFrom` at the `fromAddressId` party, `labelTo` at the other one.
 */
export interface PartyRelation {
  id: string;
  fromAddressId: string;
  toAddressId: string;
  /** What the from party is to the to party, e.g. "ist Geschäftsführer von" (master data, not translated). */
  labelFrom: string;
  /** What the to party is to the from party (same as labelFrom for symmetric types). */
  labelTo: string;
  typeName: string;
  /** The relationship type's colour as a CSS hex string; '' when unset. */
  color: string;
  /** Free-text remark; '' when none. */
  note: string;
}

/** One relationship line in a party's entry, resolved to that party's point of view. */
export interface PartyRelationLine {
  label: string;
  otherAddressId: string;
  otherName: string;
  /** The other party's role(s) in the case, comma-separated; '' when unknown. */
  otherRoles: string;
  color: string;
  note: string;
}

/** Deadline / follow-up. `type` is derived from the server type (RESPITE -> deadline). */
export interface DueDate {
  id: string;
  reason: string;
  /** ISO date (sanitized). */
  dueDate: string;
  done: boolean;
  assignee: string;
  type: 'deadline' | 'followup';
  /**
   * Colour of the calendar this entry belongs to, as a CSS hex string, resolved from the
   * configured calendars via the entry's calendar id. Empty when unknown; the view then falls
   * back to a type-based colour.
   */
  calendarColor: string;
  // Extra fields captured so the entry can be opened in the calendar editor for editing.
  description: string;
  location: string;
  /** ISO end date/time (sanitized); empty when none. */
  endDate: string;
  reminderMinutes: number;
  /** Calendar setup id this entry belongs to; needed to edit. */
  calendarId: string;
  /** Raw server type token: 'EVENT' | 'RESPITE' | 'FOLLOWUP'. */
  restType: string;
  /**
   * Case documents linked to this entry (read-only, shown as a paperclip), matched by entry id from
   * GET /v8/cases/{id}/calendar-document-links; [] when none or when the endpoint is unavailable.
   */
  documents: LinkedDocument[];
}

/** A case label ("Etikett", GET /v1/cases/{id}/tags). */
export interface CaseTag {
  id: string;
  name: string;
  /** Selected value for a list/multi-value tag; empty for a plain single-value label. */
  value: string;
}

/** A configured list-tag definition (GET /v7/configuration/tags/multivalue/case): a name + its value set. */
export interface MultiValueTagDef {
  tagName: string;
  values: string[];
}

/** A user group (all groups: GET /v6/security/groups; case's allowed groups: GET /v7/cases/{id}/groups). */
export interface CaseGroup {
  id: string;
  name: string;
  /** Short code; needed when PUTting the full authorized-group set back. */
  abbreviation: string;
}

/** An instant message linked to the case (GET /v7/cases/{id}/messages). */
export interface CaseMessage {
  id: string;
  /** ISO timestamp (sanitized). */
  sent: string;
  /** Author username. */
  sender: string;
  content: string;
}

/**
 * A link to another case ("verknüpfte Akte", GET /v8/cases/{id}/links). Links are symmetric; the
 * payload is always oriented from the requested case, so `linkedCase*` describes the other case.
 */
export interface CaseLink {
  id: string;
  /** Free-text description of the relationship ("Gegenakte", "Folgesache zu 12/24", …); '' when none. */
  description: string;
  /** ISO timestamp (sanitized); empty when unset. */
  creationDate: string;
  /** Login name of the user who created the link. */
  createdBy: string;
  linkedCaseId: string;
  /** Aktenzeichen of the other case. */
  linkedCaseFileNumber: string;
  /** Kurzrubrum of the other case. */
  linkedCaseName: string;
  /** Betreff/Grund of the other case. */
  linkedCaseReason: string;
  /** True when the other case is archived ("abgelegt"). */
  linkedCaseArchived: boolean;
}

/** Document shown in the case. */
export interface CaseDocument {
  id: string;
  name: string;
  /** Creation date, ISO (sanitized). */
  date: string;
  /** Last-change date, ISO (sanitized). */
  changeDate: string;
  /** Human-readable size (e.g. "34 KB"). */
  size: string;
  /** Raw size in bytes (for sorting). */
  sizeBytes: number;
  /** Upper-case file extension derived from the name (e.g. "PDF"). */
  ext: string;
  /**
   * Id of the folder the document lives in; empty when it belongs to the root ("Dokumente").
   * Note: root documents may carry either no folder id or the root folder's own id.
   */
  folderId: string;
  favorite: boolean;
  /** Document version (>= 1). */
  version: number;
  /** First label colour as CSS hex, or '' when unset. */
  highlight1: string;
  /** Second label colour as CSS hex, or '' when unset. */
  highlight2: string;
  /** Raw first-highlight colour value (server int; {@link HIGHLIGHT_NONE} when unset) — kept for round-tripping. */
  highlight1Value: number;
  /** Raw second-highlight colour value (server int; {@link HIGHLIGHT_NONE} when unset) — kept for round-tripping. */
  highlight2Value: number;
  /** External id (set by integrations); '' when unset — kept so metadata writes don't wipe it. */
  externalId: string;
  /** Tag/label names attached to the document. */
  tags: string[];
  /** Label name -> value for multi-value labels ('' for simple labels); drives "name: value" chips. */
  tagValues: Record<string, string>;
  /** Display title ("Bezeichnung"); '' when unset (the file name is shown instead). */
  title: string;
  /** Keywords ("Schlagworte"), normalized by the server. */
  keywords: string[];
  /** Received date ("Eingang"), ISO; '' when unset. */
  receivedDate: string;
  /** Contact id of the correspondent ("Von/An"); '' for free text or none. */
  correspondentId: string;
  /** Display name of the correspondent; '' when none. */
  correspondentName: string;
  /** {@link CORRESPONDENT_NONE}, {@link CORRESPONDENT_IN} or {@link CORRESPONDENT_OUT}. */
  correspondentDirection: number;
  /** Id of the parent document (e.g. the e-mail an attachment belongs to); '' when top level. */
  parentId: string;
  /** Number of instant messages linked to the document. */
  messageCount: number;
  /** Dictation sign ("Diktatzeichen"); '' when unset. */
  dictateSign: string;
}

/** Correspondent direction: none. */
export const CORRESPONDENT_NONE = 0;
/** Correspondent direction: incoming ("Von"). */
export const CORRESPONDENT_IN = 1;
/** Correspondent direction: outgoing ("An"). */
export const CORRESPONDENT_OUT = 2;

/** The title shown for a document: its "Bezeichnung", or the file name when none is set. */
export function docDisplayTitle(doc: CaseDocument): string {
  return doc.title?.trim() ? doc.title : doc.name;
}

/**
 * The complete extended metadata of one document (PUT /v8/cases/documents/{id}/metadata). All
 * fields are replaced; an empty field is cleared. `receivedDate` is epoch ms or null.
 */
export interface DocMetadataWrite {
  title: string | null;
  keywords: string[];
  receivedDate: number | null;
  correspondentId: string | null;
  correspondentName: string | null;
  correspondentDirection: number;
  parentId: string | null;
}

/** Keyword change mode of a bulk metadata update. */
export type KeywordOperation = 'UNCHANGED' | 'SET' | 'ADD' | 'REMOVE';

/**
 * A metadata change for several documents (PUT /v8/cases/documents/metadata): only fields whose
 * `change*` flag is set (or whose keyword operation is not UNCHANGED) are changed.
 */
export interface DocMetadataPatch {
  documentIds: string[];
  changeTitle: boolean;
  title?: string | null;
  keywordOperation: KeywordOperation;
  keywords: string[];
  changeReceivedDate: boolean;
  receivedDate?: number | null;
  changeCorrespondent: boolean;
  correspondentId?: string | null;
  correspondentName?: string | null;
  correspondentDirection?: number;
}

/** A resolved correspondent (GET /v8/cases/{id}/documents/correspondent). */
export interface DocCorrespondent {
  correspondentId: string;
  correspondentName: string;
  correspondentDirection: number;
}

/** An instant message linked to a document (GET /v8/cases/documents/{id}/messages). */
export interface DocMessage {
  id: string;
  /** ISO timestamp. */
  sent: string;
  sender: string;
  content: string;
}

/** Sentinel highlight value meaning "no colour" (Java Integer.MIN_VALUE). */
export const HIGHLIGHT_NONE = -2147483648;

/**
 * Payload for a document metadata write (PUT /v1/cases/document/update-metadata). The endpoint
 * overwrites every field from the request, so callers must resend the full current metadata and
 * change only what they intend. Pass `folderId` only to move the document (null/undefined = no move).
 */
export interface DocMetaWrite {
  id: string;
  caseId: string;
  name: string;
  /** ISO instant (UTC 'Z'); required non-null by the server. */
  creationDate: string;
  /** ISO instant (UTC 'Z'); required non-null by the server. */
  changeDate: string;
  favorite: boolean;
  highlight1: number;
  highlight2: number;
  externalId: string | null;
  /** Target folder id to move into; omit/undefined to leave the document where it is. */
  folderId?: string;
  version?: number;
}

/** A document label/tag ("Etikett"), as returned by GET /v5/cases/document/{id}/tags. */
export interface DocTag {
  id: string;
  name: string;
  value: string;
}

/**
 * A document name template ("Benennungsschema"), as returned by
 * GET /v7/configuration/document-name-templates. Applied server-side to derive a document file
 * name from a case and its placeholders.
 */
export interface DocumentNameTemplate {
  id: string;
  displayName: string;
  defaultTemplate: boolean;
}

/**
 * A case document folder (GET /v3/cases/{id}/folders). The endpoint returns the nested root
 * node directly (its `children` hold the sub-folders); `id` of the root may equal the case id.
 */
export interface DocFolder {
  id: string;
  name: string;
  children: DocFolder[];
}

/** Document sort criteria offered in the documents tab (mirrors the desktop sort toggles). */
export type DocSortKey = 'name' | 'date' | 'received' | 'size' | 'type' | 'favorite' | 'folder';
export type SortDir = 'asc' | 'desc';
/** Which date the documents view shows/sorts by (mirrors the desktop DATE_DISPLAY_MODE). */
export type DocDateMode = 'change' | 'creation';

// Preview primitives (DocPreviewKind, previewKindOf, mimeOf) now live in
// shared/document-preview.models.ts so the case detail and the fulltext search share one
// preview implementation. Re-exported here for existing importers.
export type { DocPreviewKind } from '../shared/document-preview.models';
export { previewKindOf, mimeOf } from '../shared/document-preview.models';

/** A case change-history (audit trail) entry (GET /v8/cases/{id}/history). */
export interface CaseHistoryEntry {
  id: string;
  /** Login name of the user who caused the change. */
  principal: string;
  /** Epoch milliseconds (UTC). */
  changeDate: number;
  changeDescription: string;
}

/** An invoice attached to the case (GET /v7/cases/{id}/invoices). */
export interface CaseInvoice {
  id: string;
  invoiceNumber: string;
  name: string;
  status: string;
  /** Net total. */
  total: number;
  /** Gross total (incl. VAT). */
  totalGross: number;
  currency: string;
  /** ISO date (sanitized, no [UTC] suffix); empty if unset. */
  dueDate: string;
  creationDate: string;
  description: string;
  /** Display name of the invoice type. */
  invoiceType: string;
  /** Id of the invoice type (for editing). */
  invoiceTypeId: string;
  /** Id of the number-range pool. */
  lastPoolId: string;
  /** Id of the linked recipient contact; empty if none. */
  contactId: string;
  /** Sender / law-firm profile id. */
  sender: string;
  /** BANKTRANSFER | DIRECTDEBIT | OTHER. */
  paymentType: string;
  smallBusiness: boolean;
  periodFrom: string;
  periodTo: string;
}

/** Writable invoice ("Beleg") — the Stammdaten of an invoice (positions are managed separately). */
export interface InvoiceWrite {
  id?: string;
  caseId: string;
  name: string;
  description: string;
  /** Id of the invoice type. */
  invoiceType: string;
  /** Id of the number-range pool. */
  lastPoolId: string;
  contactId?: string;
  sender?: string;
  status: string;
  paymentType: string;
  smallBusiness: boolean;
  currency: string;
  creationDate?: string;
  dueDate?: string;
  periodFrom?: string;
  periodTo?: string;
  total?: number;
  totalGross?: number;
}

/** A line item ("Position") of an invoice. */
export interface InvoicePositionItem {
  id: string;
  name: string;
  description: string;
  /** Sort order. */
  position: number;
  taxRate: number;
  units: number;
  unitPrice: number;
  /** Net line total (units * unitPrice). */
  total: number;
  invoiceId: string;
}

/** Writable invoice line item. */
export interface InvoicePositionWrite {
  id?: string;
  name: string;
  description: string;
  position: number;
  taxRate: number;
  units: number;
  unitPrice: number;
  total: number;
}

/** An invoice type ("Rechnungsart", GET /v7/invoices/types). */
export interface InvoiceType {
  id: string;
  displayName: string;
  description: string;
  /** Whether the type counts toward turnover ("umsatzwirksam"). */
  turnOver: boolean;
}

/** An invoice number-range pool ("Nummernkreis", GET /v7/invoices/pools). */
export interface InvoicePool {
  id: string;
  displayName: string;
  smallBusiness: boolean;
  paymentTerm: number;
}

/** A payment attached to the case (GET /v8/cases/{id}/payments). */
export interface CasePayment {
  id: string;
  paymentNumber: string;
  name: string;
  reason: string;
  status: string;
  total: number;
  currency: string;
  /** ISO date (sanitized, no [UTC] suffix); empty if unset. */
  targetDate: string;
  creationDate: string;
  description: string;
  /** Id of the linked recipient contact; empty if none. */
  contactId: string;
  /** Login id of the paying user ("Absender"); empty if none. */
  sender: string;
  /** SEPATRANSFER | OTHER. */
  paymentType: string;
}

/** Payload for creating/updating a payment (PUT /v8/cases/{caseId}/payments[/{id}]). */
export interface PaymentWrite {
  id?: string;
  caseId: string;
  name: string;
  description: string;
  reason: string;
  status: string;
  paymentType: string;
  contactId?: string;
  sender?: string;
  total: number;
  currency: string;
  /** ISO instant (UTC 'Z'); omit to let the server default. */
  targetDate?: string;
}

/**
 * An entry of the case account ("Aktenkonto", GET /v7/cases/{id}/accountentries). Each entry
 * has up to three debit/credit pairs: earnings/spendings (fees), escrow in/out (Fremdgeld)
 * and expenditures in/out (Auslagen). `total` is the entry's net effect on the balance.
 */
export interface AccountEntry {
  id: string;
  /** ISO date (sanitized, no [UTC] suffix); empty if unset. */
  date: string;
  description: string;
  /** Resolved display name of the linked contact; empty if none. */
  contact: string;
  /** Einnahmen (credit). */
  earnings: number;
  /** Ausgaben (debit). */
  spendings: number;
  /** Fremdgeld-Eingang (credit). */
  escrowIn: number;
  /** Fremdgeld-Ausgang (debit). */
  escrowOut: number;
  /** Auslagen-Eingang (credit). */
  expendituresIn: number;
  /** Auslagen-Ausgang (debit). */
  expendituresOut: number;
  /** Net effect on the balance: (earnings+escrowIn+expendituresIn) - (spendings+escrowOut+expendituresOut). */
  total: number;
  /** Id of the linked contact ("von / an"); empty if none. */
  contactId: string;
  /** Id of the linked invoice ("Beleg"); empty if none. */
  invoiceId: string;
}

/**
 * Writable case account entry ("Buchung"). entryDate is an ISO datetime the server (JSON-B) parses
 * (offset with a colon, or 'Z'). contactId/invoiceId link the "von/an" and "Beleg" fields (optional).
 */
export interface AccountEntryWrite {
  id?: string;
  entryDate: string;
  contactId?: string;
  invoiceId?: string;
  description: string;
  earnings: number;
  spendings: number;
  escrowIn: number;
  escrowOut: number;
  expendituresIn: number;
  expendituresOut: number;
}

/**
 * A timesheet ("Zeitwerk"/project) of the case (GET /v7/cases/{id}/timesheets — open ones only).
 * The web view fills `positions` with a follow-up call per timesheet.
 */
export interface CaseTimesheet {
  id: string;
  name: string;
  description: string;
  /** Rounding granularity in minutes for its positions. */
  interval: number;
  /** True when a net budget cap applies. */
  limited: boolean;
  /** Net budget cap (only meaningful when limited). */
  limit: number;
  /** Percentage of the budget consumed (server-computed). */
  percentageDone: number;
  /** 10 = open ("offen"), 20 = closed ("geschlossen"). */
  status: number;
  /** The owning case (present on GET; used by the cross-case running view). */
  caseId?: string;
  caseFileNumber?: string;
  caseName?: string;
}

/** A single time entry within a timesheet (GET /v8/timesheets/{id}/positions). */
export interface TimesheetPosition {
  id: string;
  name: string;
  description: string;
  /** User/principal who logged the entry. */
  principal: string;
  /** ISO timestamp (sanitized); empty if unset. */
  started: string;
  /** ISO timestamp (sanitized); empty while running. */
  stopped: string;
  /** Hourly rate (net). */
  unitPrice: number;
  taxRate: number;
  /** Net line total (server-computed with the timesheet's rounding interval). */
  total: number;
  timesheetId: string;
  /** Set once billed; empty/absent while unbilled. */
  invoiceId: string;
  /** True when started but not stopped (a live timer). */
  running: boolean;
}

/**
 * Writable case master data (RestfulCaseV2 shape, all optional). The editor clones the raw DTO
 * loaded from GET /v2/cases/{id} so fields not shown in the form (custom1-3, group, externalId)
 * round-trip unchanged on update. `archived` is the server's short flag (0/1).
 */
export interface CaseWrite {
  id?: string;
  fileNumber?: string;
  name?: string;
  reason?: string;
  subjectField?: string;
  lawyer?: string;
  assistant?: string;
  claimNumber?: string;
  claimValue?: number;
  notice?: string;
  archived?: number;
  custom1?: string;
  custom2?: string;
  custom3?: string;
  group?: string;
  externalId?: string;
}

/** A configured party/involvement type (GET /v1/cases/party/types) for the add-party dropdown. */
export interface PartyTypeOption {
  name: string;
  /** CSS hex colour ('' when none). */
  color: string;
  placeHolder: boolean;
  /** The party type's placeholder code (e.g. "MANDANT"), '' when none. */
  placeHolderKey: string;
}

/** A contact search hit for the add-party picker (GET /v8/contacts/page). */
export interface ContactRef {
  id: string;
  label: string;
}

/** A login-enabled user for the Anwalt/Sachbearbeiter dropdowns (GET /v6/security/users). */
export interface CaseUserRef {
  principalId: string;
  displayName: string;
  /** Whether the user is a lawyer (default "Anwalt" of new cases). */
  lawyer?: boolean;
}

/** Payload to link a contact to a case as a party (PUT /v1/cases/party/create). */
export interface PartyWrite {
  caseId: string;
  addressId: string;
  involvementType: string;
}

/** Editable party fields sent to PUT /v1/cases/party/update (mirrors RestfulPartyV1). */
export interface PartyUpdate {
  id: string;
  caseId: string;
  addressId: string;
  involvementType: string;
  reference: string;
  contact: string;
  custom1: string;
  custom2: string;
  custom3: string;
}

/** Writable timesheet (project) fields sent to the v8 create/update endpoints. */
export interface TimesheetWrite {
  id?: string;
  name: string;
  description: string;
  /** Rounding interval in minutes. */
  interval: number;
  limited: boolean;
  /** Net budget cap (only meaningful when limited). */
  limit: number;
  /** 10 = open, 20 = closed. */
  status: number;
}

/**
 * Writable time-entry (position) fields. `started`/`stopped` are server-format datetime strings
 * (yyyy-MM-ddTHH:mm:ss±HHMM); omitted for the stopwatch start/stop calls where the server timestamps.
 */
export interface PositionWrite {
  name: string;
  description: string;
  started?: string;
  stopped?: string;
  unitPrice: number;
  taxRate: number;
  /** Login name of the user the time is logged for (defaults server-side to the caller). */
  principal?: string;
}

/** A running time entry enriched with its timesheet/case, for the cross-case running view. */
export interface RunningPosition {
  position: TimesheetPosition;
  timesheet: CaseTimesheet;
}

/** A predefined position template (GET /v8/timesheets/{id}/templates) for pre-filling entries. */
export interface PositionTemplate {
  id: string;
  name: string;
  description: string;
  unitPrice: number;
  taxRate: number;
}

/** Full case (RestfulCaseV1 + related collections + derived status). */
export interface CaseDetail {
  id: string;
  fileNumber: string;
  name: string;
  reason: string;
  subjectField: string;
  lawyer: string;
  assistant: string;
  claimNumber: string;
  claimValue: number;
  notice: string;
  archived: boolean;
  status: CaseStatus;
  parties: Party[];
  dueDates: DueDate[];
  documents: CaseDocument[];
  /** Root of the case document folder tree; null when the case has no folder structure. */
  rootFolder: DocFolder | null;
}
