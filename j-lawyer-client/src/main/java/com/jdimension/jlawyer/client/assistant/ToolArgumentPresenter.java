package com.jdimension.jlawyer.client.assistant;

import com.jdimension.jlawyer.ai.ToolDefinition;
import com.jdimension.jlawyer.ai.ToolParameter;
import com.jdimension.jlawyer.persistence.AddressBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.persistence.ClaimComponentType;
import com.jdimension.jlawyer.persistence.ClaimReason;
import com.jdimension.jlawyer.persistence.InterestType;
import com.jdimension.jlawyer.persistence.PaymentAllocationMode;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.log4j.Logger;
import org.json.simple.JsonObject;
import org.json.simple.Jsoner;

/**
 * Prepares the arguments of a tool call for the approval dialog: short German labels instead of
 * the parameter descriptions written for the model, dates, amounts, flags and enum values in the
 * form users know from j-lawyer, and case, contact and document IDs resolved to their names.
 *
 * <p>Anything that cannot be formatted or resolved is shown as it was passed. The presenter never
 * changes the arguments that are executed.</p>
 */
public class ToolArgumentPresenter {

    private static final Logger log = Logger.getLogger(ToolArgumentPresenter.class.getName());

    /** How a parameter value is displayed. */
    public enum Kind {
        TEXT, LONGTEXT, CASE_ID, CONTACT_ID, DOCUMENT_ID, DATE, DATETIME, AMOUNT, PERCENT, BOOLEAN, ENUM
    }

    /**
     * Resolves IDs to display names. Every method returns null if the ID is unknown or cannot be
     * read by the current user.
     */
    public interface IdResolver {

        String resolveCase(String id);

        String resolveContact(String id);

        String resolveDocument(String id);
    }

    /** One row of the approval dialog's parameter table. */
    public static final class PresentedArgument {

        private final String name;
        private final String label;
        private final String value;
        private final String tooltip;
        private final Kind kind;
        private final String rawValue;

        PresentedArgument(String name, String label, String value, String tooltip, Kind kind, String rawValue) {
            this.name = name;
            this.label = label;
            this.value = value;
            this.tooltip = tooltip;
            this.kind = kind;
            this.rawValue = rawValue;
        }

        public String getName() {
            return name;
        }

        public String getLabel() {
            return label;
        }

        public String getValue() {
            return value;
        }

        public String getTooltip() {
            return tooltip;
        }

        public Kind getKind() {
            return kind;
        }

        public String getRawValue() {
            return rawValue;
        }
    }

    private static final class Spec {

        private final String label;
        private final Kind kind;
        private final Map<String, String> enumLabels;

        Spec(String label, Kind kind, Map<String, String> enumLabels) {
            this.label = label;
            this.kind = kind;
            this.enumLabels = enumLabels;
        }
    }

    private static final int MAX_FALLBACK_LABEL = 40;

    private static final Map<String, Spec> BY_PARAM = new HashMap<>();
    private static final Map<String, Spec> BY_TOOL_PARAM = new HashMap<>();

    private static final DateTimeFormatter OUT_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter OUT_DATETIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final DateTimeFormatter IN_DATETIME_SPACE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm[:ss]");

    static {
        // cases, contacts, documents
        param("caseId", "Akte", Kind.CASE_ID);
        param("targetCaseId", "Zielakte", Kind.CASE_ID);
        param("fileNumber", "Aktenzeichen", Kind.TEXT);
        param("contactId", "Kontakt", Kind.CONTACT_ID);
        param("contactIdA", "Erster Kontakt", Kind.CONTACT_ID);
        param("contactIdB", "Zweiter Kontakt", Kind.CONTACT_ID);
        param("correspondentContactId", "Von/An (Kontakt)", Kind.CONTACT_ID);
        param("creditorContactId", "Gläubiger", Kind.CONTACT_ID);
        param("debtorContactId", "Schuldner", Kind.CONTACT_ID);
        param("recipientContactId", "Rechnungsempfänger", Kind.CONTACT_ID);
        param("documentId", "Dokument", Kind.DOCUMENT_ID);
        param("documentIds", "Dokumente", Kind.DOCUMENT_ID);
        param("attachmentDocumentIds", "Anhänge", Kind.DOCUMENT_ID);
        toolParam("set_document_parent", "parentId", "Übergeordnetes Dokument", Kind.DOCUMENT_ID);

        // dates
        param("claimDate", "Forderungsdatum", Kind.DATE);
        param("dueDate", "Fällig am", Kind.DATE);
        param("fromDate", "Von", Kind.DATE);
        param("toDate", "Bis", Kind.DATE);
        param("interestFrom", "Zinsbeginn", Kind.DATE);
        param("keyDate", "Stichtag", Kind.DATE);
        param("paymentDate", "Zahlungseingang", Kind.DATE);
        param("periodFrom", "Leistungszeitraum von", Kind.DATE);
        param("periodTo", "Leistungszeitraum bis", Kind.DATE);
        param("receivedDate", "Eingangsdatum", Kind.DATE);
        param("beginDate", "Beginn", Kind.DATETIME);
        param("endDate", "Ende", Kind.DATETIME);
        param("startDate", "Beginn", Kind.DATETIME);
        param("stopDate", "Ende", Kind.DATETIME);

        // amounts and rates
        param("amount", "Betrag", Kind.AMOUNT);
        toolParam("book_claim_payment", "amount", "Zahlungsbetrag", Kind.AMOUNT);
        param("unitPrice", "Einzelpreis", Kind.AMOUNT);
        param("units", "Menge", Kind.TEXT);
        param("taxRate", "Steuersatz", Kind.PERCENT);
        param("interestRate", "Zinssatz", Kind.PERCENT);
        param("currency", "Währung", Kind.TEXT);

        // flags
        param("active", "Etikett setzen", Kind.BOOLEAN);
        param("createIfMissing", "Ordner ggf. anlegen", Kind.BOOLEAN);
        param("deleteScan", "Scan danach löschen", Kind.BOOLEAN);
        param("html", "HTML-Nachricht", Kind.BOOLEAN);
        param("includeArchived", "Archivierte Akten einbeziehen", Kind.BOOLEAN);
        param("includeAttachments", "Anhänge einbeziehen", Kind.BOOLEAN);
        param("includeCases", "Akten mitliefern", Kind.BOOLEAN);
        param("interestOnService", "Zinsen ab Zustellung", Kind.BOOLEAN);
        param("paymentClaim", "Entgeltforderung", Kind.BOOLEAN);
        param("saveAttachments", "Anhänge separat ablegen", Kind.BOOLEAN);
        param("saveDraftOnly", "Nur als Entwurf ablegen", Kind.BOOLEAN);
        param("unreadOnly", "Nur ungelesene", Kind.BOOLEAN);
        param("useSignature", "Signatur anhängen", Kind.BOOLEAN);

        // longer texts
        param("body", "Nachrichtentext", Kind.LONGTEXT);
        param("content", "Inhalt", Kind.LONGTEXT);
        param("generatedText", "Generierter Text", Kind.LONGTEXT);
        param("notice", "Aktennotiz", Kind.LONGTEXT);
        param("description", "Beschreibung", Kind.LONGTEXT);
        param("comment", "Beschreibung", Kind.LONGTEXT);
        toolParam("book_claim_payment", "description", "Verwendungszweck", Kind.TEXT);

        // plain texts
        param("subject", "Betreff", Kind.TEXT);
        param("to", "An", Kind.TEXT);
        param("cc", "Kopie (CC)", Kind.TEXT);
        param("bcc", "Blindkopie (BCC)", Kind.TEXT);
        param("summary", "Betreff", Kind.TEXT);
        param("location", "Ort", Kind.TEXT);
        param("calendar", "Kalender", Kind.TEXT);
        param("assignee", "Verantwortlich", Kind.TEXT);
        param("lawyer", "Anwalt", Kind.TEXT);
        param("assistant", "Sachbearbeiter", Kind.TEXT);
        param("principal", "Gebucht von", Kind.TEXT);
        param("sender", "Absender", Kind.TEXT);
        param("recipient", "Empfänger", Kind.TEXT);
        param("recipients", "Empfänger", Kind.TEXT);
        param("reason", "Grund/Gegenstand", Kind.TEXT);
        param("subjectField", "Sachgebiet", Kind.TEXT);
        param("group", "Eigentümergruppe", Kind.TEXT);
        param("groups", "Gruppen", Kind.TEXT);
        param("query", "Suchbegriff", Kind.TEXT);
        param("title", "Bezeichnung", Kind.TEXT);
        param("fileName", "Dateiname", Kind.TEXT);
        param("newFileName", "Neuer Dateiname", Kind.TEXT);
        param("newName", "Neuer Dateiname", Kind.TEXT);
        param("keywords", "Schlagworte", Kind.TEXT);
        param("tags", "Etiketten", Kind.TEXT);
        param("tagName", "Etikett", Kind.TEXT);
        param("tagValue", "Etikettwert", Kind.TEXT);
        param("templateName", "Vorlage", Kind.TEXT);
        param("templateFolder", "Vorlagenordner", Kind.TEXT);
        param("letterHead", "Briefkopf", Kind.TEXT);
        param("folderName", "Ordnername", Kind.TEXT);
        param("partyType", "Beteiligtentyp", Kind.TEXT);
        param("reference", "Zeichen des Beteiligten", Kind.TEXT);
        param("invoicePool", "Rechnungskreis", Kind.TEXT);
        param("invoiceType", "Rechnungstyp", Kind.TEXT);
        param("claimReasonReference", "Belegzeichen", Kind.TEXT);
        param("salutation", "Anrede", Kind.TEXT);
        param("firstName", "Vorname", Kind.TEXT);
        param("company", "Firma", Kind.TEXT);
        param("street", "Straße", Kind.TEXT);
        param("streetNumber", "Hausnummer", Kind.TEXT);
        param("zipCode", "PLZ", Kind.TEXT);
        param("city", "Ort", Kind.TEXT);
        param("country", "Land", Kind.TEXT);
        param("email", "E-Mail", Kind.TEXT);
        param("phone", "Telefon", Kind.TEXT);
        param("mobile", "Mobiltelefon", Kind.TEXT);
        param("fax", "Fax", Kind.TEXT);
        param("website", "Webseite", Kind.TEXT);
        param("complimentaryClose", "Grußformel", Kind.TEXT);
        param("reminderMinutes", "Erinnerung (Minuten vorher)", Kind.TEXT);
        param("url", "Webseite", Kind.TEXT);
        param("folderId", "Ordner", Kind.TEXT);
        param("targetFolderId", "Zielordner", Kind.TEXT);
        param("parentFolderId", "Übergeordneter Ordner", Kind.TEXT);
        param("ledgerId", "Forderungskonto", Kind.TEXT);
        param("invoiceId", "Rechnung", Kind.TEXT);
        param("eventId", "Ereignis", Kind.TEXT);
        param("timesheetId", "Timesheet", Kind.TEXT);
        param("messageRef", "Nachricht", Kind.TEXT);
        param("messageId", "Nachricht", Kind.TEXT);
        param("mailboxId", "Postfach", Kind.TEXT);
        param("safeId", "beA-Postfach (SAFE-ID)", Kind.TEXT);
        toolParam("create_contact", "name", "Nachname", Kind.TEXT);
        toolParam("create_or_get_contact", "name", "Nachname", Kind.TEXT);
        toolParam("update_contact", "name", "Nachname", Kind.TEXT);
        toolParam("create_claim_ledger", "name", "Bezeichnung", Kind.TEXT);
        toolParam("add_claim_component", "name", "Bezeichnung", Kind.TEXT);
        toolParam("create_event", "type", "Ereignistyp", Kind.TEXT);
        toolParam("update_event", "type", "Ereignistyp", Kind.TEXT);
        toolParam("set_tag", "id", "Objekt", Kind.TEXT);

        // enums
        Map<String, String> componentTypes = new LinkedHashMap<>();
        for (ClaimComponentType t : ClaimComponentType.values()) {
            componentTypes.put(t.name(), t.getLabel());
        }
        toolEnum("add_claim_component", "type", "Art der Position", componentTypes);

        Map<String, String> claimReasons = new LinkedHashMap<>();
        for (ClaimReason r : ClaimReason.values()) {
            claimReasons.put(r.name(), r.getLabel());
        }
        enumParam("claimReason", "Anspruchsbegründung", claimReasons);

        Map<String, String> allocationModes = new LinkedHashMap<>();
        for (PaymentAllocationMode m : PaymentAllocationMode.values()) {
            allocationModes.put(m.name(), m.getLabel());
        }
        enumParam("allocationMode", "Tilgungsmodus", allocationModes);

        Map<String, String> interestTypes = new LinkedHashMap<>();
        interestTypes.put("NONE", "unverzinst");
        for (InterestType t : InterestType.values()) {
            interestTypes.put(t.name(), t.toString());
        }
        enumParam("interestType", "Zinsart", interestTypes);

        enumParam("gender", "Geschlecht", labels("MALE", "männlich", "FEMALE", "weiblich", "OTHER", "divers",
                "LEGALENTITY", "juristische Person", "UNDEFINED", "unbekannt"));
        enumParam("correspondentDirection", "Von/An", labels("in", "Von", "out", "An", "none", "Von/An entfernen"));
        enumParam("keywordOperation", "Schlagworte", labels("add", "ergänzen", "remove", "entfernen", "set", "ersetzen"));
        enumParam("target", "Art des Objekts", labels("document", "Dokument", "case", "Akte", "contact", "Kontakt"));
        enumParam("paymentType", "Zahlungsart", labels("BANKTRANSFER", "Überweisung", "DIRECTDEBIT", "Lastschrift", "OTHER", "Sonstige"));
        enumParam("scope", "Suchbereich", labels("inbox", "Posteingang", "all", "alle Ordner"));
        enumParam("dateField", "Datumsfeld", labels("created", "Erstelldatum", "received", "Eingangsdatum"));
        enumParam("source", "Quelle", labels("all", "alle", "federal", "Bundesgerichte", "oldp", "Open Legal Data"));
    }

    private static void param(String name, String label, Kind kind) {
        BY_PARAM.put(name, new Spec(label, kind, null));
    }

    private static void toolParam(String tool, String name, String label, Kind kind) {
        BY_TOOL_PARAM.put(tool + "." + name, new Spec(label, kind, null));
    }

    private static void enumParam(String name, String label, Map<String, String> values) {
        BY_PARAM.put(name, new Spec(label, Kind.ENUM, values));
    }

    private static void toolEnum(String tool, String name, String label, Map<String, String> values) {
        BY_TOOL_PARAM.put(tool + "." + name, new Spec(label, Kind.ENUM, values));
    }

    private static Map<String, String> labels(String... pairs) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            m.put(pairs[i], pairs[i + 1]);
        }
        return m;
    }

    private final IdResolver resolver;
    private final Map<String, String> resolvedCache = new HashMap<>();

    /**
     * @param resolver resolves IDs to names; may be null, then IDs are shown as passed
     */
    public ToolArgumentPresenter(IdResolver resolver) {
        this.resolver = resolver;
    }

    /**
     * Resolver that reads cases, contacts and documents from the server. Must not be used on the
     * event dispatch thread.
     *
     * @return a resolver; lookup failures yield null
     */
    public static IdResolver remoteResolver() {
        return new IdResolver() {
            @Override
            public String resolveCase(String id) {
                try {
                    JLawyerServiceLocator locator = ToolJsonUtils.getLocator();
                    ArchiveFileBean c = locator.lookupArchiveFileServiceRemote().getArchiveFile(id);
                    if (c == null) {
                        return null;
                    }
                    String name = c.getName() == null ? "" : c.getName().trim();
                    return name.isEmpty() ? c.getFileNumber() : c.getFileNumber() + " \u00b7 " + name;
                } catch (Throwable t) {
                    log.debug("unable to resolve case " + id + " for the approval dialog", t);
                    return null;
                }
            }

            @Override
            public String resolveContact(String id) {
                try {
                    AddressBean a = ToolJsonUtils.getLocator().lookupAddressServiceRemote().getAddress(id);
                    return a == null ? null : a.toDisplayName();
                } catch (Throwable t) {
                    log.debug("unable to resolve contact " + id + " for the approval dialog", t);
                    return null;
                }
            }

            @Override
            public String resolveDocument(String id) {
                try {
                    ArchiveFileDocumentsBean d = ToolJsonUtils.getLocator().lookupArchiveFileServiceRemote().getDocument(id);
                    return d == null ? null : d.getName();
                } catch (Throwable t) {
                    log.debug("unable to resolve document " + id + " for the approval dialog", t);
                    return null;
                }
            }
        };
    }

    /**
     * Builds the rows for the approval dialog: parameters in the order of the tool definition,
     * arguments unknown to the definition last, empty values left out.
     *
     * @param toolDef the tool definition, may be null
     * @param toolId the tool ID as called by the model
     * @param argumentsJson the arguments as JSON object
     * @return the rows; empty if there are no arguments or the JSON cannot be parsed
     */
    public List<PresentedArgument> present(ToolDefinition toolDef, String toolId, String argumentsJson) {
        List<PresentedArgument> rows = new ArrayList<>();
        JsonObject args;
        try {
            Object parsed = Jsoner.deserialize(argumentsJson);
            if (!(parsed instanceof JsonObject)) {
                return rows;
            }
            args = (JsonObject) parsed;
        } catch (Exception ex) {
            return rows;
        }
        String tool = ToolRegistry.normalizeToolName(toolId);

        Map<String, ToolParameter> defined = new LinkedHashMap<>();
        if (toolDef != null && toolDef.getParameters() != null) {
            for (ToolParameter p : toolDef.getParameters()) {
                defined.put(p.getName(), p);
            }
        }
        Set<String> order = new LinkedHashSet<>();
        for (String name : defined.keySet()) {
            if (args.containsKey(name)) {
                order.add(name);
            }
        }
        order.addAll(args.keySet());

        for (String name : order) {
            Object val = args.get(name);
            if (val == null || val.toString().trim().isEmpty()) {
                continue;
            }
            ToolParameter param = defined.get(name);
            rows.add(presentOne(tool, name, param == null ? null : param.getDescription(), val.toString().trim(), args));
        }
        return rows;
    }

    /**
     * Formats a single argument as in the approval dialog's parameter table (dates, amounts,
     * percentages, flags, enum labels), without resolving IDs. Used for the call summaries.
     *
     * @param toolId the tool ID as called by the model
     * @param name the parameter name
     * @param args all arguments of the call (some formats depend on other arguments)
     * @return the formatted value; an empty string if the argument is missing or empty
     */
    public static String formatArgument(String toolId, String name, JsonObject args) {
        if (args == null) {
            return "";
        }
        Object val = args.get(name);
        if (val == null || val.toString().trim().isEmpty()) {
            return "";
        }
        return new ToolArgumentPresenter(null)
                .presentOne(ToolRegistry.normalizeToolName(toolId), name, null, val.toString().trim(), args)
                .getValue();
    }

    private PresentedArgument presentOne(String tool, String name, String description, String raw, JsonObject args) {
        Spec spec = BY_TOOL_PARAM.get(tool + "." + name);
        if (spec == null) {
            spec = BY_PARAM.get(name);
        }
        String label = spec != null ? spec.label : fallbackLabel(description, name);
        Kind kind = spec != null ? spec.kind : Kind.TEXT;

        // set_tag: the meaning of "id" depends on the target
        if ("set_tag".equals(tool) && "id".equals(name)) {
            String target = String.valueOf(args.get("target"));
            if ("case".equalsIgnoreCase(target)) {
                kind = Kind.CASE_ID;
                label = "Akte";
            } else if ("contact".equalsIgnoreCase(target)) {
                kind = Kind.CONTACT_ID;
                label = "Kontakt";
            } else if ("document".equalsIgnoreCase(target)) {
                kind = Kind.DOCUMENT_ID;
                label = "Dokument";
            }
        }

        String value = formatValue(kind, spec, name, raw, args);
        StringBuilder tooltip = new StringBuilder(name);
        if (description != null && !description.isEmpty()) {
            tooltip.append(": ").append(description);
        }
        if (!value.equals(raw)) {
            tooltip.append("\nWert: ").append(raw);
        }
        return new PresentedArgument(name, label, value, tooltip.toString(), kind, raw);
    }

    private String formatValue(Kind kind, Spec spec, String name, String raw, JsonObject args) {
        switch (kind) {
            case CASE_ID:
            case CONTACT_ID:
            case DOCUMENT_ID:
                return resolveIds(kind, raw);
            case DATE:
            case DATETIME:
                return formatDate(raw);
            case AMOUNT:
                return formatAmount(raw, args.get("currency"));
            case PERCENT:
            {
                String number = formatNumber(raw);
                if (number == null) {
                    return raw;
                }
                if ("interestRate".equals(name) && "BASIS_RELATED".equalsIgnoreCase(String.valueOf(args.get("interestType")))) {
                    return number + " Prozentpunkte über dem Basiszinssatz";
                }
                return number + " %";
            }
            case BOOLEAN:
                if ("true".equalsIgnoreCase(raw)) {
                    return "Ja";
                }
                if ("false".equalsIgnoreCase(raw)) {
                    return "Nein";
                }
                return raw;
            case ENUM:
                if (spec != null && spec.enumLabels != null) {
                    for (Map.Entry<String, String> e : spec.enumLabels.entrySet()) {
                        if (e.getKey().equalsIgnoreCase(raw)) {
                            return e.getValue();
                        }
                    }
                }
                return raw;
            default:
                return raw;
        }
    }

    private String resolveIds(Kind kind, String raw) {
        if (resolver == null) {
            return raw;
        }
        String[] ids = raw.split(",");
        List<String> names = new ArrayList<>();
        for (String id : ids) {
            String trimmed = id.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String key = kind + ":" + trimmed;
            String resolved;
            if (resolvedCache.containsKey(key)) {
                resolved = resolvedCache.get(key);
            } else {
                try {
                    if (kind == Kind.CASE_ID) {
                        resolved = resolver.resolveCase(trimmed);
                    } else if (kind == Kind.CONTACT_ID) {
                        resolved = resolver.resolveContact(trimmed);
                    } else {
                        resolved = resolver.resolveDocument(trimmed);
                    }
                } catch (RuntimeException ex) {
                    resolved = null;
                }
                resolvedCache.put(key, resolved);
            }
            names.add(resolved == null || resolved.trim().isEmpty() ? trimmed : resolved.trim());
        }
        return names.isEmpty() ? raw : String.join("\n", names);
    }

    static String formatDate(String raw) {
        String s = raw.trim();
        try {
            return LocalDate.parse(s).format(OUT_DATE);
        } catch (DateTimeParseException ignored) {
            // try the next format
        }
        try {
            return LocalDateTime.parse(s).format(OUT_DATETIME);
        } catch (DateTimeParseException ignored) {
            // try the next format
        }
        try {
            return OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.systemDefault()).format(OUT_DATETIME);
        } catch (DateTimeParseException ignored) {
            // try the next format
        }
        try {
            return LocalDateTime.parse(s, IN_DATETIME_SPACE).format(OUT_DATETIME);
        } catch (DateTimeParseException ignored) {
            return raw;
        }
    }

    static String formatAmount(String raw, Object currency) {
        BigDecimal amount = parseDecimal(raw);
        if (amount == null) {
            return raw;
        }
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.GERMANY));
        String cur = currency == null ? "" : currency.toString().trim();
        String symbol = (cur.isEmpty() || "EUR".equalsIgnoreCase(cur)) ? "\u20ac" : cur.toUpperCase(Locale.ROOT);
        return df.format(amount) + " " + symbol;
    }

    static String formatNumber(String raw) {
        BigDecimal number = parseDecimal(raw);
        if (number == null) {
            return null;
        }
        DecimalFormat df = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.GERMANY));
        return df.format(number);
    }

    /**
     * Parses "1000.5", "1000,50" or "1.000,50".
     */
    static BigDecimal parseDecimal(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim().replace("\u20ac", "").replace("EUR", "").replace("%", "").trim();
        if (s.isEmpty()) {
            return null;
        }
        if (s.contains(",")) {
            s = s.replace(".", "").replace(",", ".");
        }
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * Short label taken from a parameter description written for the model: the text before the
     * first colon, bracket or semicolon, at most about 40 characters; the parameter name if there
     * is no description.
     */
    static String fallbackLabel(String description, String name) {
        if (description == null || description.trim().isEmpty()) {
            return name;
        }
        String s = description.trim();
        if (s.toLowerCase(Locale.ROOT).startsWith("optional")) {
            s = s.substring("optional".length()).replaceFirst("^[\\s:,]+", "");
        }
        int cut = s.length();
        for (String stop : new String[]{":", "(", ";", ". ", ", z.", " - "}) {
            int i = s.indexOf(stop);
            if (i > 0 && i < cut) {
                cut = i;
            }
        }
        s = s.substring(0, cut).trim();
        if (s.isEmpty()) {
            return name;
        }
        if (s.length() > MAX_FALLBACK_LABEL) {
            int space = s.lastIndexOf(' ', MAX_FALLBACK_LABEL);
            s = s.substring(0, space > 10 ? space : MAX_FALLBACK_LABEL).trim() + "\u2026";
        }
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
