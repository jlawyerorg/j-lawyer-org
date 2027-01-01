/**
 * Declarative catalog of settings sections per role-scoped screen. Each screen renders its sections
 * through the shared {@link SettingsScreenComponent}, which groups them by `groupKey`, lets the user
 * search by title/keywords, and renders the matching editor for the selected section's `kind`.
 *
 * Collapsing the desktop's ~65 menu items into these lists is the whole point: most are just option
 * groups ("Wertevorrat"), edited by one generic editor keyed on `optionGroup`.
 */

/** Which editor renders a section's detail pane. */
export type SectionKind = 'optionGroup' | 'users' | 'groups' | 'firmProfile'
  | 'invoiceTypes' | 'invoicePools' | 'invoicePositions' | 'financeSettings' | 'partyTypes'
  | 'caseNumbering' | 'folderTemplates' | 'scanSettings' | 'backupSettings'
  | 'stirlingSettings' | 'beaSettings' | 'simpleTags' | 'multiValueTags' | 'searchIndex' | 'customFields' | 'cardDavSync'
  | 'nameTemplates' | 'calendarSetups' | 'calendarEntryTemplates' | 'bankStatementConfigs'
  | 'timesheetTemplates' | 'timesheetSettings'
  | 'assistantServers' | 'assistantPrompts' | 'assistantReplacements'
  | 'systemMailbox' | 'security' | 'serverMonitoring' | 'systemReport' | 'webhooks' | 'officeSettings'
  | 'contactRelationTypes' | 'templateFiles';

export interface SettingsSection {
  /** Stable id (also the list-selection key). */
  id: string;
  /** i18n key for the section title. */
  titleKey: string;
  /** i18n key for the group subheading it sits under. */
  groupKey: string;
  /** Extra raw search terms (space-separated), matched alongside the translated title. */
  keywords?: string;
  kind: SectionKind;
  /** Option-group key for `kind === 'optionGroup'`. */
  optionGroup?: string;
  /** Entity type ('case' | 'address' | 'document') for `kind === 'simpleTags'` and `'multiValueTags'`. */
  entityType?: string;
  /** Which templates `kind === 'templateFiles'` manages. */
  templateKind?: 'documents' | 'letterheads';
}

/** Helper for the many option-group value-list sections. */
function optGroup(id: string, titleKey: string, groupKey: string, optionGroup: string, keywords = ''): SettingsSection {
  return { id, titleKey, groupKey, kind: 'optionGroup', optionGroup, keywords };
}

const G_ADDR = 'settings.group.addresses';
const G_CASE = 'settings.group.cases';
const G_DOC = 'settings.group.documents';
const G_FIN = 'settings.group.finance';
const G_TIME = 'settings.group.timeTracking';
const G_USERS = 'settings.group.users';
const G_FIRM = 'settings.group.firm';
const G_INVOICING = 'settings.group.invoicing';
const G_PARTIES = 'settings.group.parties';
const G_CASECONFIG = 'settings.group.caseConfig';
const G_DOCCONFIG = 'settings.group.documents';
const G_CALENDAR = 'settings.group.calendar';
const G_ASSISTANT = 'settings.group.assistant';
const G_SECURITY = 'settings.group.security';
const G_INTEGRATION = 'settings.group.integration';

/** "Allgemein" screen — dictionaries/value lists open to any user (edit needs option-group roles). */
export const GENERAL_SECTIONS: SettingsSection[] = [
  optGroup('salutation', 'settings.section.salutation', G_ADDR, 'address.salutation', 'anrede'),
  optGroup('title', 'settings.section.title', G_ADDR, 'address.title', 'anrede titel'),
  optGroup('titleInAddress', 'settings.section.titleInAddress', G_ADDR, 'address.titleinaddress', 'briefkopf'),
  optGroup('complimentaryClose', 'settings.section.complimentaryClose', G_ADDR, 'address.complimentaryclose', 'grussformel'),
  optGroup('degreePrefix', 'settings.section.degreePrefix', G_ADDR, 'address.degreeprefix', 'akademisch grad'),
  optGroup('degreeSuffix', 'settings.section.degreeSuffix', G_ADDR, 'address.degreesuffix', 'akademisch grad'),
  optGroup('profession', 'settings.section.profession', G_ADDR, 'address.profession', 'beruf'),
  optGroup('contactRole', 'settings.section.contactRole', G_ADDR, 'address.role', 'rolle funktion'),
  optGroup('legalForm', 'settings.section.legalForm', G_ADDR, 'address.legalform', 'rechtsform'),
  optGroup('nationality', 'settings.section.nationality', G_ADDR, 'address.nationality', 'staatsangehoerigkeit'),
  optGroup('state', 'settings.section.state', G_ADDR, 'address.state', 'bundesland'),
  optGroup('country', 'settings.section.country', G_ADDR, 'address.country', 'land'),
  { id: 'addressTags', titleKey: 'settings.section.addressTags', groupKey: G_ADDR, kind: 'simpleTags', entityType: 'address', keywords: 'etikett label farbe' },
  { id: 'addressMvTags', titleKey: 'settings.section.addressMvTags', groupKey: G_ADDR, kind: 'multiValueTags', entityType: 'address', keywords: 'listenetikett etikett label werteliste mehrwert' },

  optGroup('subjectField', 'settings.section.subjectField', G_CASE, 'archiveFile.subjectField', 'sachgebiet'),
  { id: 'caseTags', titleKey: 'settings.section.caseTags', groupKey: G_CASE, kind: 'simpleTags', entityType: 'case', keywords: 'etikett label akte farbe' },
  { id: 'caseMvTags', titleKey: 'settings.section.caseMvTags', groupKey: G_CASE, kind: 'multiValueTags', entityType: 'case', keywords: 'listenetikett etikett label werteliste mehrwert akte' },

  { id: 'documentTemplates', titleKey: 'settings.section.documentTemplates', groupKey: G_DOC, kind: 'templateFiles', templateKind: 'documents', keywords: 'vorlage dokumentvorlage briefvorlage schriftsatz odt ods docx ordner' },
  { id: 'letterheads', titleKey: 'settings.section.letterheads', groupKey: G_DOC, kind: 'templateFiles', templateKind: 'letterheads', keywords: 'briefkopf briefpapier vorlage odt docx' },
  { id: 'documentTags', titleKey: 'settings.section.documentTags', groupKey: G_DOC, kind: 'simpleTags', entityType: 'document', keywords: 'etikett label dokument farbe' },
  { id: 'documentMvTags', titleKey: 'settings.section.documentMvTags', groupKey: G_DOC, kind: 'multiValueTags', entityType: 'document', keywords: 'listenetikett etikett label werteliste mehrwert dokument' },
  optGroup('pdfStamps', 'settings.section.pdfStamps', G_DOC, 'document.pdfstamps', 'stempel'),

  optGroup('currency', 'settings.section.currency', G_FIN, 'invoice.currency', 'waehrung'),
  optGroup('taxRates', 'settings.section.taxRates', G_FIN, 'invoice.taxrates', 'steuersatz mwst'),

  optGroup('timeIncrements', 'settings.section.timeIncrements', G_TIME, 'timesheet.intervalminutes', 'taktung zeiterfassung'),

  { id: 'assistantPrompts', titleKey: 'settings.section.assistantPrompts', groupKey: G_ASSISTANT, kind: 'assistantPrompts', keywords: 'ingo ki ai assistent prompt eigene vorlage' },
  { id: 'assistantReplacements', titleKey: 'settings.section.assistantReplacements', groupKey: G_ASSISTANT, kind: 'assistantReplacements', keywords: 'ingo ki ai assistent ersetzung diktat transkription' },
];

/** "Administration" screen — needs adminRole. */
export const ADMINISTRATION_SECTIONS: SettingsSection[] = [
  { id: 'firmProfile', titleKey: 'settings.section.firmProfile', groupKey: G_FIRM, kind: 'firmProfile', keywords: 'kanzlei kanzleidaten firma stammdaten bank' },
  { id: 'partyTypes', titleKey: 'settings.section.partyTypes', groupKey: G_PARTIES, kind: 'partyTypes', keywords: 'beteiligte beteiligtentyp partei mandant gegner rolle' },
  { id: 'contactRelationTypes', titleKey: 'settings.section.contactRelationTypes', groupKey: G_ADDR, kind: 'contactRelationTypes', keywords: 'beziehung beziehungsart kontaktbeziehung verwandtschaft familie vertretung' },
  { id: 'customFields', titleKey: 'settings.section.customFields', groupKey: G_CASECONFIG, kind: 'customFields', keywords: 'eigene felder benutzerdefiniert adresse akte beteiligter custom' },
  { id: 'caseNumbering', titleKey: 'settings.section.caseNumbering', groupKey: G_CASECONFIG, kind: 'caseNumbering', keywords: 'aktenzeichen nummerierung nummernschema akte schema az' },
  { id: 'folderTemplates', titleKey: 'settings.section.folderTemplates', groupKey: G_CASECONFIG, kind: 'folderTemplates', keywords: 'aktenstruktur ordner ordnerstruktur vorlage dokumente ordnervorlage' },
  { id: 'invoiceTypes', titleKey: 'settings.section.invoiceTypes', groupKey: G_INVOICING, kind: 'invoiceTypes', keywords: 'belegart rechnung typ beleg' },
  { id: 'invoicePools', titleKey: 'settings.section.invoicePools', groupKey: G_INVOICING, kind: 'invoicePools', keywords: 'belegnummer nummernkreis rechnungsnummer' },
  { id: 'invoicePositions', titleKey: 'settings.section.invoicePositions', groupKey: G_INVOICING, kind: 'invoicePositions', keywords: 'belegposition vorlage position rechnung' },
  { id: 'financeSettings', titleKey: 'settings.section.financeSettings', groupKey: G_INVOICING, kind: 'financeSettings', keywords: 'girocode epc qr finanzen einstellungen' },
  { id: 'bankStatementConfigs', titleKey: 'settings.section.bankStatementConfigs', groupKey: G_INVOICING, kind: 'bankStatementConfigs', keywords: 'kontoauszug import csv bank buchen umsatz' },
  { id: 'nameTemplates', titleKey: 'settings.section.nameTemplates', groupKey: G_DOCCONFIG, kind: 'nameTemplates', keywords: 'dateiname benennung benennungsschema schema dokument name vorlage' },
  { id: 'calendarSetups', titleKey: 'settings.section.calendarSetups', groupKey: G_CALENDAR, kind: 'calendarSetups', keywords: 'kalender caldav synchronisation nextcloud termine fristen wiedervorlage' },
  { id: 'calendarEntryTemplates', titleKey: 'settings.section.calendarEntryTemplates', groupKey: G_CALENDAR, kind: 'calendarEntryTemplates', keywords: 'ereignisvorlage kalender termin vorlage wiedervorlage' },
  { id: 'timesheetTemplates', titleKey: 'settings.section.timesheetTemplates', groupKey: G_TIME, kind: 'timesheetTemplates', keywords: 'zeiterfassung position vorlage taetigkeit stundensatz' },
  { id: 'timesheetSettings', titleKey: 'settings.section.timesheetSettings', groupKey: G_TIME, kind: 'timesheetSettings', keywords: 'zeiterfassung parallel eingabeformat einstellungen' },
  { id: 'assistantServers', titleKey: 'settings.section.assistantServers', groupKey: G_ASSISTANT, kind: 'assistantServers', keywords: 'ingo ki ai assistent server verbindung llm openai ollama' },
  { id: 'security', titleKey: 'settings.section.security', groupKey: G_SECURITY, kind: 'security', keywords: 'sicherheit passwort komplexität security password' },
  { id: 'webhooks', titleKey: 'settings.section.webhooks', groupKey: G_INTEGRATION, kind: 'webhooks', keywords: 'webhook web hook integration ereignis event url' },
  { id: 'users', titleKey: 'settings.section.users', groupKey: G_USERS, kind: 'users', keywords: 'nutzer benutzer rollen' },
  { id: 'groups', titleKey: 'settings.section.groups', groupKey: G_USERS, kind: 'groups', keywords: 'gruppen' },
];

const G_SYSTEM = 'settings.group.system';

/** "System" screen — needs sysAdminRole. */
export const SYSTEM_SECTIONS: SettingsSection[] = [
  { id: 'scanSettings', titleKey: 'settings.section.scanSettings', groupKey: G_SYSTEM, kind: 'scanSettings', keywords: 'scan ocr texterkennung verzeichnis überwachung' },
  { id: 'backupSettings', titleKey: 'settings.section.backupSettings', groupKey: G_SYSTEM, kind: 'backupSettings', keywords: 'backup datensicherung sicherung zeitplan datenbank verschlüsselung' },
  { id: 'stirlingSettings', titleKey: 'settings.section.stirlingSettings', groupKey: G_SYSTEM, kind: 'stirlingSettings', keywords: 'stirling pdf endpoint dokumentenverarbeitung' },
  { id: 'officeSettings', titleKey: 'settings.section.officeSettings', groupKey: G_SYSTEM, kind: 'officeSettings', keywords: 'office collabora onlyoffice wopi editor browser bearbeiten dokument bearbeitung word writer' },
  { id: 'beaSettings', titleKey: 'settings.section.beaSettings', groupKey: G_SYSTEM, kind: 'beaSettings', keywords: 'bea anwaltspostfach endpoint integration' },
  { id: 'searchIndex', titleKey: 'settings.section.searchIndex', groupKey: G_SYSTEM, kind: 'searchIndex', keywords: 'volltextsuche suchindex lucene index neu erfassen' },
  { id: 'cardDavSync', titleKey: 'settings.section.cardDavSync', groupKey: G_SYSTEM, kind: 'cardDavSync', keywords: 'adressbuch nextcloud carddav synchronisation kontakte sync' },
  { id: 'systemMailbox', titleKey: 'settings.section.systemMailbox', groupKey: G_SYSTEM, kind: 'systemMailbox', keywords: 'systempostfach smtp mail e-mail versand benachrichtigung postfach' },
  { id: 'serverMonitoring', titleKey: 'settings.section.serverMonitoring', groupKey: G_SYSTEM, kind: 'serverMonitoring', keywords: 'monitoring überwachung cpu ram disk speicher auslastung schwellwert' },
  { id: 'systemReport', titleKey: 'settings.section.systemReport', groupKey: G_SYSTEM, kind: 'systemReport', keywords: 'systemreport bericht protokoll log serverinformationen diagnose' },
];
