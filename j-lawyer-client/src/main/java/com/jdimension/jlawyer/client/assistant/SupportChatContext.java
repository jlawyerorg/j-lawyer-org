/*
 * Copyright (C) 2026 Jens Kutschke
 *
 * This file is part of j-lawyer.org.
 *
 * j-lawyer.org is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * j-lawyer.org is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with j-lawyer.org.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.jdimension.jlawyer.client.assistant;

import com.jdimension.jlawyer.ai.AiCapability;
import com.jdimension.jlawyer.client.settings.ClientSettings;
import com.jdimension.jlawyer.persistence.AppOptionGroupBean;
import com.jdimension.jlawyer.persistence.CalendarSetup;
import com.jdimension.jlawyer.persistence.DocumentFolderTemplate;
import com.jdimension.jlawyer.persistence.EventTypes;
import com.jdimension.jlawyer.persistence.FormTypeBean;
import com.jdimension.jlawyer.persistence.InvoicePool;
import com.jdimension.jlawyer.persistence.PartyTypeBean;
import com.jdimension.jlawyer.server.constants.OptionConstants;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.apache.log4j.Logger;

/**
 * Describes the configuration of this installation (party types with their placeholder prefixes,
 * case data sheets, subject fields, tags, calendars, folder templates, invoice number pools) for
 * the support chat, so that answers from the handbook can refer to this installation.
 *
 * Only names and structural data are included - no personal data and never any credentials
 * (e.g. of cloud calendars).
 */
public class SupportChatContext {

    private static final Logger log = Logger.getLogger(SupportChatContext.class.getName());

    // keeps the system prompt small even with a large number of e.g. tags
    private static final int MAX_ENTRIES_PER_SECTION = 150;

    private SupportChatContext() {
    }

    /**
     * Returns a copy of the capability whose system prompt is extended by the given context. If the
     * capability carries no system prompt (e.g. an older j-lawyer-ai that does not deliver it), the
     * capability is returned unchanged: a client-side system prompt replaces the one of the action,
     * so sending the context alone would drop the support instructions.
     *
     * @param c the capability
     * @param context the context block, see {@link #build()}
     * @return the extended copy, or the capability itself
     */
    public static AiCapability withContext(AiCapability c, String context) {
        if (c == null || context == null || context.isBlank()) {
            return c;
        }
        String systemPrompt = c.getSystemPrompt();
        if (systemPrompt == null || systemPrompt.isBlank()) {
            log.warn("support capability " + c.getActionId() + " has no system prompt - installation context is not added");
            return c;
        }
        try {
            AiCapability clone = (AiCapability) c.clone();
            clone.setSystemPrompt(systemPrompt + "\n\n" + context);
            return clone;
        } catch (CloneNotSupportedException ex) {
            log.error("unable to copy support capability " + c.getActionId(), ex);
            return c;
        }
    }

    /**
     * Builds the context block describing the configuration of this installation. Sections that
     * cannot be loaded are left out.
     *
     * @return the context as Markdown, or an empty string if nothing could be loaded
     */
    public static String build() {
        JLawyerServiceLocator locator;
        try {
            locator = JLawyerServiceLocator.getInstance(ClientSettings.getInstance().getLookupProperties());
        } catch (Exception ex) {
            log.error("unable to build the installation context for the support chat", ex);
            return "";
        }

        StringBuilder sections = new StringBuilder();

        try {
            List<String> lines = new ArrayList<>();
            for (PartyTypeBean pt : locator.lookupSystemManagementRemote().getPartyTypes()) {
                lines.add(pt.getName() + " - Platzhalterpräfix " + pt.getPlaceHolder());
            }
            appendSection(sections, "Beteiligtentypen", "Platzhalter eines Beteiligten setzen sich aus dem Präfix des Beteiligtentyps und dem Feld zusammen, z. B. {{PRÄFIX_NAME}}.", lines);
        } catch (Exception ex) {
            log.warn("unable to load party types for the support chat context", ex);
        }

        try {
            List<String> lines = new ArrayList<>();
            for (FormTypeBean ft : locator.lookupFormsServiceRemote().getAllFormTypes()) {
                if (!FormTypeBean.TYPE_PLUGIN.equals(ft.getUsageType())) {
                    continue;
                }
                lines.add(ft.getName() + " - Platzhalterpräfix " + ft.getPlaceHolder() + " (Version " + ft.getVersion() + ")");
            }
            appendSection(sections, "Falldatenblätter", null, lines);
        } catch (Exception ex) {
            log.warn("unable to load case data sheets for the support chat context", ex);
        }

        try {
            Map<String, AppOptionGroupBean[]> groups = locator.lookupSystemManagementRemote().getOptionGroups(Arrays.asList(
                    OptionConstants.OPTIONGROUP_SUBJECTFIELDS,
                    OptionConstants.OPTIONGROUP_ARCHIVEFILETAGS,
                    OptionConstants.OPTIONGROUP_DOCUMENTTAGS,
                    OptionConstants.OPTIONGROUP_ADDRESSTAGS));
            appendSection(sections, "Sachgebiete", null, optionValues(groups.get(OptionConstants.OPTIONGROUP_SUBJECTFIELDS)));
            appendSection(sections, "Etiketten für Akten", null, optionValues(groups.get(OptionConstants.OPTIONGROUP_ARCHIVEFILETAGS)));
            appendSection(sections, "Etiketten für Dokumente", null, optionValues(groups.get(OptionConstants.OPTIONGROUP_DOCUMENTTAGS)));
            appendSection(sections, "Etiketten für Kontakte", null, optionValues(groups.get(OptionConstants.OPTIONGROUP_ADDRESSTAGS)));
        } catch (Exception ex) {
            log.warn("unable to load subject fields and tags for the support chat context", ex);
        }

        try {
            List<String> lines = new ArrayList<>();
            for (CalendarSetup cs : locator.lookupCalendarServiceRemote().getAllCalendarSetups()) {
                // display name and type only - never host, user or password of a cloud calendar
                lines.add(cs.getDisplayName() + " (" + eventTypeName(cs.getEventType()) + ")");
            }
            appendSection(sections, "Kalender", null, lines);
        } catch (Exception ex) {
            log.warn("unable to load calendars for the support chat context", ex);
        }

        try {
            List<String> lines = new ArrayList<>();
            for (DocumentFolderTemplate t : locator.lookupArchiveFileServiceRemote().getAllFolderTemplates()) {
                lines.add(t.getName());
            }
            appendSection(sections, "Ordnervorlagen für Akten", null, lines);
        } catch (Exception ex) {
            log.warn("unable to load folder templates for the support chat context", ex);
        }

        try {
            List<String> lines = new ArrayList<>();
            for (InvoicePool p : locator.lookupInvoiceServiceRemote().getAllInvoicePools()) {
                lines.add(p.getDisplayName() + " - Muster " + p.getPattern());
            }
            appendSection(sections, "Rechnungsnummernkreise", null, lines);
        } catch (Exception ex) {
            log.warn("unable to load invoice number pools for the support chat context", ex);
        }

        if (sections.length() == 0) {
            return "";
        }
        return "## Konfiguration dieser Installation\n\n"
                + "Die folgenden Angaben beschreiben die Konfiguration der j-lawyer.org-Installation, mit der der Benutzer arbeitet. "
                + "Nutze sie, um Antworten aus dem Handbuch auf diese Installation zu beziehen, z. B. mit den konkreten Namen und Platzhaltern. "
                + "Sie ersetzen nicht die Suche im Handbuch.\n"
                + sections;
    }

    private static List<String> optionValues(AppOptionGroupBean[] options) {
        List<String> values = new ArrayList<>();
        if (options != null) {
            for (AppOptionGroupBean o : options) {
                if (o.getValue() != null && !o.getValue().isBlank()) {
                    values.add(o.getValue());
                }
            }
        }
        return values;
    }

    private static String eventTypeName(int eventType) {
        switch (eventType) {
            case EventTypes.EVENTTYPE_FOLLOWUP:
                return "Wiedervorlagen";
            case EventTypes.EVENTTYPE_RESPITE:
                return "Fristen";
            case EventTypes.EVENTTYPE_EVENT:
                return "Termine";
            default:
                return "Typ " + eventType;
        }
    }

    private static void appendSection(StringBuilder sb, String title, String hint, List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        sb.append("\n### ").append(title).append("\n");
        if (hint != null) {
            sb.append(hint).append("\n");
        }
        int count = 0;
        for (String line : lines) {
            if (count == MAX_ENTRIES_PER_SECTION) {
                sb.append("- ... und ").append(lines.size() - MAX_ENTRIES_PER_SECTION).append(" weitere\n");
                break;
            }
            sb.append("- ").append(line).append("\n");
            count++;
        }
    }
}
