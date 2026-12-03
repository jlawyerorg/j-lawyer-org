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
import com.jdimension.jlawyer.ai.AiRequestStatus;
import com.jdimension.jlawyer.ai.AiResponse;
import com.jdimension.jlawyer.ai.ConfigurationData;
import com.jdimension.jlawyer.ai.ConfigurationUtils;
import com.jdimension.jlawyer.ai.InputData;
import com.jdimension.jlawyer.ai.OutputData;
import com.jdimension.jlawyer.client.settings.ClientSettings;
import com.jdimension.jlawyer.persistence.AssistantConfig;
import com.jdimension.jlawyer.services.IntegrationServiceRemote;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.log4j.Logger;

/**
 * Lets an AI model suggest a short, meaningful title for a chat, based on the beginning of the
 * conversation. Called once per finished chat, in the background.
 *
 * Naming does not use the (usually large) model of the chat, which would be blocked for a long
 * time, but the first interactive capability of type "summarize".
 */
public final class ChatTitleGenerator {

    private static final Logger log = Logger.getLogger(ChatTitleGenerator.class.getName());

    /**
     * number of words of the conversation the model gets to name it
     */
    public static final int NAMING_WORDS = 300;

    private static final int MAX_TITLE_LENGTH = 80;
    private static final long MAX_WAIT_MILLIS = 180000L;

    private static final String SYSTEM_PROMPT = "Du gibst Unterhaltungen in einer Kanzleisoftware einen Titel. "
            + "Antworte ausschließlich mit einem prägnanten deutschen Titel aus höchstens 8 Wörtern (max. 60 Zeichen), "
            + "der das Thema nennt und, falls vorhanden, Aktenzeichen oder Beteiligte. "
            + "Keine Anführungszeichen, kein Punkt am Ende, keine Erklärung.";

    private static final String PROMPT = "Gib der folgenden Unterhaltung einen prägnanten deutschen Titel aus höchstens 8 Wörtern. "
            + "Antworte nur mit dem Titel.";

    private ChatTitleGenerator() {
    }

    /**
     * Asks the first interactive "summarize" capability for a title. Blocks until the model answered -
     * call it in a background thread.
     *
     * @param namingText the beginning of the conversation, see
     * {@link AiChatTranscript#toNamingText}
     * @param anonymize true if personal data must be replaced before the request leaves (the chat
     * was anonymized)
     * @param conversationId the conversation of an anonymized chat, may be null
     * @return the title, or null if there is no such capability or the model gave no usable answer
     * @throws Exception if the request fails
     */
    public static String generateTitle(String namingText, boolean anonymize, String conversationId) throws Exception {
        if (namingText == null || namingText.trim().isEmpty()) {
            return null;
        }

        Map<AssistantConfig, List<AiCapability>> capabilities = AssistantAccess.getInstance().filterCapabilities(AiCapability.REQUESTTYPE_SUMMARIZE, AiCapability.INPUTTYPE_STRING, AiCapability.USAGETYPE_INTERACTIVE);
        AssistantConfig config = null;
        AiCapability capability = null;
        for (Map.Entry<AssistantConfig, List<AiCapability>> e : capabilities.entrySet()) {
            if (e.getValue() != null && !e.getValue().isEmpty()) {
                config = e.getKey();
                capability = e.getValue().get(0);
                break;
            }
        }
        if (capability == null) {
            log.info("No interactive summarize capability available - AI chat is not named");
            return null;
        }

        List<ConfigurationData> promptConfigs = null;
        if (capability.getConfigurationValues() != null && !capability.getConfigurationValues().isEmpty()) {
            promptConfigs = ConfigurationUtils.fromProperties(capability.getConfigurationValues());
        }

        List<InputData> inputs = new ArrayList<>();
        InputData stringInput = new InputData();
        stringInput.setType(InputData.TYPE_STRING);
        stringInput.setStringData(namingText);
        inputs.add(stringInput);

        JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(ClientSettings.getInstance().getLookupProperties());
        IntegrationServiceRemote svc = locator.lookupIntegrationServiceRemote();
        long start = System.currentTimeMillis();
        log.info("AI chat title request started with '" + capability.getName() + "' (" + capability.getModelRef() + ", " + namingText.length() + " chars, anonymize=" + anonymize + ")");
        AiRequestStatus status = svc.submitAssistantRequest(config, capability.getRequestType(), capability.getActionId(), capability.getModelRef(), PROMPT, SYSTEM_PROMPT, capability.isAsyncRecommended(), new ArrayList<>(), inputs, null, promptConfigs, null, anonymize, conversationId);
        if (status == null || status.isError()) {
            log.warn("AI chat title request failed: " + (status == null ? "no status" : status.getStatusDetails()));
            return null;
        }

        List<OutputData> output = null;
        if (status.isAsync()) {
            AiResponse res = svc.getAssistantRequestStatus(config, status.getRequestId());
            while (res != null && AiResponse.STATUS_EXECUTING.equals(res.getStatus())) {
                if (System.currentTimeMillis() - start > MAX_WAIT_MILLIS) {
                    log.warn("AI chat title request timed out");
                    return null;
                }
                Thread.sleep(1000);
                res = svc.getAssistantRequestStatus(config, status.getRequestId());
            }
            if (res == null || !AiResponse.STATUS_FINISHED.equals(res.getStatus())) {
                log.warn("AI chat title request ended with status " + (res == null ? "null" : res.getStatus() + ": " + res.getStatusMessage()));
                return null;
            }
            output = res.getOutputData();
        } else if (status.getResponse() != null) {
            output = status.getResponse().getOutputData();
        }

        StringBuilder text = new StringBuilder();
        if (output != null) {
            for (OutputData o : output) {
                if (OutputData.TYPE_STRING.equalsIgnoreCase(o.getType()) && o.getStringData() != null) {
                    text.append(o.getStringData()).append('\n');
                }
            }
        }
        String title = cleanTitle(text.toString());
        log.info("AI chat title request finished after " + (System.currentTimeMillis() - start) + " ms: " + (title == null ? "no usable title" : "'" + title + "'"));
        return title;
    }

    /**
     * Extracts the title from the answer of the model: drops reasoning blocks, takes the first
     * line, removes markdown, quotes and a "Titel:" prefix and limits the length.
     *
     * @param answer the answer of the model
     * @return the title, or null if nothing is left
     */
    static String cleanTitle(String answer) {
        if (answer == null) {
            return null;
        }
        String text = answer.replaceAll("(?s)<think>.*?</think>", "");
        // an unterminated reasoning block contains no title
        text = text.replaceAll("(?s)<think>.*", "");
        String title = null;
        for (String line : text.split("\\r?\\n")) {
            if (!line.trim().isEmpty()) {
                title = line.trim();
                break;
            }
        }
        if (title == null) {
            return null;
        }
        title = title.replaceAll("^#+\\s*", "").replace("**", "").replace("__", "");
        title = title.replaceAll("^(?i)(titel|title)\\s*:\\s*", "");
        title = title.replaceAll("^[\"'„“”«»‚‘’`*]+", "").replaceAll("[\"'„“”«»‚‘’`*]+$", "");
        title = title.replaceAll("\\.+$", "").trim();
        if (title.length() > MAX_TITLE_LENGTH) {
            title = title.substring(0, MAX_TITLE_LENGTH).trim();
        }
        return title.isEmpty() ? null : title;
    }
}
