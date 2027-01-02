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
package com.jdimension.jlawyer.services;

import com.jdimension.jlawyer.events.InstantMessageCreatedEvent;
import com.jdimension.jlawyer.persistence.AppUserBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.ArchiveFileGroupsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.Group;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.InstantMessage;
import com.jdimension.jlawyer.persistence.InstantMessageFacadeLocal;
import com.jdimension.jlawyer.persistence.InstantMessageMention;
import com.jdimension.jlawyer.persistence.InstantMessageMentionFacadeLocal;
import com.jdimension.jlawyer.persistence.utils.StringGenerator;
import com.jdimension.jlawyer.server.services.settings.UserSettingsKeys;
import com.jdimension.jlawyer.server.utils.InstantMessagingUtil;
import com.jdimension.jlawyer.server.utils.SecurityUtils;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Resource;
import javax.annotation.security.RolesAllowed;
import javax.ejb.EJB;
import javax.ejb.SessionContext;
import javax.ejb.Stateless;
import javax.enterprise.event.Event;
import javax.inject.Inject;
import javax.jms.JMSConnectionFactory;
import javax.jms.JMSContext;
import javax.jms.ObjectMessage;
import org.apache.log4j.Logger;
import org.jlawyer.notification.OutgoingMailRequest;

/**
 *
 * @author jens
 */
@Stateless
public class MessagingService implements MessagingServiceRemote, MessagingServiceLocal {

    private static final Logger log = Logger.getLogger(MessagingService.class.getName());

    SimpleDateFormat dfDate = new SimpleDateFormat("dd.MM.yyyy");
    SimpleDateFormat dfTime = new SimpleDateFormat("HH:mm");

    @Resource
    private SessionContext context;

    @EJB
    private InstantMessageFacadeLocal messageFacade;
    @EJB
    private InstantMessageMentionFacadeLocal mentionFacade;
    @EJB
    private ArchiveFileBeanFacadeLocal caseFacade;
    @EJB
    private ArchiveFileGroupsBeanFacadeLocal caseGroupsFacade;
    @EJB
    private ArchiveFileDocumentsBeanFacadeLocal docFacade;
    @EJB
    private SecurityServiceLocal securityFacade;
    @EJB
    private SystemManagementLocal systemManagement;
    @EJB
    private SingletonServiceLocal singleton;

    @Inject
    Event<InstantMessageCreatedEvent> newMessageEvent;

    @Inject
    @JMSConnectionFactory("java:/JmsXA")
    private JMSContext jmsContext;

    @Resource(lookup = "java:/jms/queue/outgoingMailProcessorQueue")
    private javax.jms.Queue outgoingMailQueue;

    @Override
    @RolesAllowed({"loginRole"})
    public InstantMessage submitMessage(InstantMessage message) throws Exception {

        if (message.getContent() == null || message.getContent().trim().isEmpty()) {
            throw new Exception("Nachricht ohne Inhalt");
        }

        StringGenerator idGen = new StringGenerator();
        String messageId = idGen.getID().toString();
        message.setId(messageId);
        Date sentDate = new Date();
        message.setSent(sentDate);

        if (message.getDocumentContext() != null) {
            ArchiveFileDocumentsBean docContext = message.getDocumentContext();
            String docId = docContext.getId();
            if (docId != null) {
                ArchiveFileDocumentsBean foundDoc = this.docFacade.find(docId);
                if (foundDoc != null) {
                    message.setCaseContext(foundDoc.getArchiveFileKey());
                } else {
                    throw new Exception("Nachricht wurde für ein Dokument übermittelt, das Dokument kann jedoch nicht gefunden werden!");
                }
            } else {
                throw new Exception("Nachricht wurde für ein Dokument übermittelt, das Dokument hat jedoch keine ID!");
            }
        }

        if (message.getCaseContext() != null) {
            // resolve the case from the database - never trust the case object sent by the caller
            ArchiveFileBean caseContext = message.getCaseContext().getId() == null ? null : this.caseFacade.find(message.getCaseContext().getId());
            if (caseContext == null) {
                throw new Exception("Nachricht wurde für eine Akte übermittelt, die Akte kann jedoch nicht gefunden werden!");
            }
            this.checkCaseAccess(caseContext);
            message.setCaseContext(caseContext);
        }

        this.messageFacade.create(message);
        InstantMessage newMessage = this.messageFacade.find(messageId);

        List<AppUserBean> users = this.securityFacade.getUsersHavingRole("loginRole");
        List<InstantMessageMention> mentions = InstantMessagingUtil.extractMentions(message, users);
        for (InstantMessageMention m : mentions) {
            m.setId(idGen.getID().toString());
            m.setMessage(newMessage);
            m.setDone(false);
            m.setStatusChanged(null);
            this.mentionFacade.create(m);
            String principalId = m.getPrincipal();
            AppUserBean notifyTo = this.systemManagement.getUser(principalId);
            if (notifyTo != null) {
                boolean notificationEnabled = notifyTo.getSettingAsBoolean(UserSettingsKeys.NOTIFICATION_EVENT_INSTANTMESSAGEMENTION, true);
                if (notificationEnabled && notifyTo.getEmail() != null) {
                    OutgoingMailRequest omr = new OutgoingMailRequest();
                    omr.setTo(notifyTo.getEmail());
                    omr.setSubject("Du wurdest in einer Nachricht erwähnt");
                    omr.setMainCaption("Du wurdest in einer Sofortnachricht erwähnt");
                    omr.setSubCaption(m.getMessage().getSender() + " schrieb am " + dfDate.format(m.getMessage().getSent()) + " um " + dfTime.format(m.getMessage().getSent()) + ":");
                    StringBuilder body = new StringBuilder();
                    body.append("\"").append(m.getMessage().getContent()).append("\"\n");
                    if (m.getMessage().getCaseContext() != null) {
                        body.append("\nAkte: ").append(m.getMessage().getCaseContext().getFileNumber()).append(" ").append(m.getMessage().getCaseContext().getName());
                    }
                    if (m.getMessage().getDocumentContext() != null) {
                        body.append("\nDokument: ").append(m.getMessage().getDocumentContext().getName());
                    }
                    omr.setBodyContent(body.toString());
                    this.publishOutgoingMailRequest(omr);
                }
            }
        }

        this.singleton.setLatestInstantMessageReceived(sentDate.getTime());

        InstantMessageCreatedEvent evt = new InstantMessageCreatedEvent();
        evt.setMessageId(messageId);
        evt.setContent(newMessage.getContent());
        if (newMessage.getCaseContext() != null) {
            evt.setCaseContext(newMessage.getCaseContext().getId());
        }
        if (newMessage.getDocumentContext() != null) {
            evt.setDocumentContext(newMessage.getDocumentContext().getId());
        }
        ArrayList<String> mentioned = new ArrayList<>();
        for (int i = 0; i < mentions.size(); i++) {
            mentioned.add(mentions.get(i).getPrincipal());
        }
        evt.setMentioned(mentioned);
        evt.setSender(newMessage.getSender());
        evt.setSent(newMessage.getSent());
        this.newMessageEvent.fireAsync(evt);

        return this.messageFacade.find(messageId);
    }

    private void publishOutgoingMailRequest(OutgoingMailRequest req) {
        try {
            ObjectMessage msg = this.jmsContext.createObjectMessage(req);
            jmsContext.createProducer().send(outgoingMailQueue, msg);

        } catch (Exception ex) {
            log.error("could not publish outgoing mail request", ex);
        }
    }

    @Override
    @RolesAllowed({"loginRole"})
    public boolean deleteMessage(String messageId) throws Exception {
        InstantMessage m = this.messageFacade.find(messageId);
        if (m != null) {
            this.checkCaseAccess(m.getCaseContext());
            this.messageFacade.remove(m);
        } else {
            return false;
        }
        return true;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<InstantMessage> getMessagesSince(Date since) throws Exception {
        return getMessagesSince(since, 750);
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<InstantMessage> getMessagesSince(Date since, int maxNumberOfMessages) throws Exception {
        // only query the database if mentions are requested 
        if (this.singleton.getLatestInstantMessageReceived() < 0) {
            // after server startup
            List<InstantMessage> messages = this.messageFacade.findSince(since);
            if (messages != null && !messages.isEmpty()) {
                this.singleton.setLatestInstantMessageReceived(messages.get(messages.size() - 1).getSent().getTime());
            } else {
                this.singleton.setLatestInstantMessageReceived(since.getTime());
            }

            return filterForRelevantMessages(messages, this.context.getCallerPrincipal().getName(), maxNumberOfMessages);
        } else if (since.getTime() < this.singleton.getLatestInstantMessageReceived()) {
            // new message have been received
            List<InstantMessage> messages = this.messageFacade.findSince(since);
            if (messages != null && !messages.isEmpty()) {
                this.singleton.setLatestInstantMessageReceived(messages.get(messages.size() - 1).getSent().getTime());
            } else {
                this.singleton.setLatestInstantMessageReceived(since.getTime());
            }
            return filterForRelevantMessages(messages, this.context.getCallerPrincipal().getName(), maxNumberOfMessages);
        } else {
            return null;
        }
    }

    private List<InstantMessage> filterForRelevantMessages(List<InstantMessage> unfiltered, String principalId, int maxNumberOfMessages) {
        List<InstantMessage> relevantMessages = new ArrayList<>();
        List<InstantMessage> openMentionMessages = new ArrayList<>();

        // Performance: load user groups only once
        List<Group> userGroups = new ArrayList<>();
        try {
            userGroups = securityFacade.getGroupsForUser(principalId);
        } catch (Throwable t) {
            log.error("Unable to determine groups for user " + principalId, t);
        }

        // Performance: cache for already checked cases (many messages per case)
        Map<String, Boolean> caseAccessCache = new HashMap<>();

        // Separate the messages with open mentions, those will never be filtered out
        for (InstantMessage m : unfiltered) {
            if (messageRelevantForUser(m, principalId, userGroups, caseAccessCache)) {
                if (m.hasOpenMentions()) {
                    openMentionMessages.add(m);
                } else {
                    relevantMessages.add(m);
                }
            }
        }

        // Restrict the number of relevant messages
        int size = relevantMessages.size();
        List<InstantMessage> limitedRelevantMessages = relevantMessages.subList(Math.max(0, size - maxNumberOfMessages), size);

        // Combine both lists
        List<InstantMessage> finalMessages = new ArrayList<>(openMentionMessages);
        finalMessages.addAll(limitedRelevantMessages);

        // Sort the combined list by sent date, handling nulls properly
        finalMessages.sort(Comparator.comparing(InstantMessage::getSent, Comparator.nullsLast(Comparator.naturalOrder())));

        return finalMessages;
    }

    private boolean messageRelevantForUser(InstantMessage m, String principalId, List<Group> userGroups, Map<String, Boolean> caseAccessCache) {
        // message sent in a case context - check case access
        if (m.getCaseContext() != null) {
            String caseId = m.getCaseContext().getId();
            // cache lookup: has this case already been checked?
            if (caseAccessCache.containsKey(caseId)) {
                return caseAccessCache.get(caseId);
            }
            // perform authorization check
            boolean hasAccess = SecurityUtils.checkGroupsForCase(userGroups, m.getCaseContext(), caseGroupsFacade);
            caseAccessCache.put(caseId, hasAccess);
            return hasAccess;
        }

        // message sent by the user
        if (m.getSender() != null && m.getSender().equals(principalId)) {
            return true;
        }

        // user has been mentioned
        if (m.getMentionFor(principalId) != null) {
            return true;
        }

        // no case context, sent to all
        if (m.getCaseContext() == null && !m.hasMentions()) {
            return true;
        }

        return false;

    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<InstantMessage> getMessagesForCase(String caseId) throws Exception {
        ArchiveFileBean caseContext = this.caseFacade.find(caseId);
        if (caseContext == null) {
            log.error("message requested for an invalid case id: " + caseId);
            throw new Exception("Akte mit ID " + caseId + " kann nicht gefunden werden!");
        }

        // check case access permissions
        SecurityUtils.checkGroupsForCase(
            context.getCallerPrincipal().getName(),
            caseContext,
            this.securityFacade,
            this.caseGroupsFacade.findByCase(caseContext)
        );

        return this.messageFacade.findByCaseContext(caseContext);
    }

    @Override
    @RolesAllowed({"loginRole"})
    public Map<String, Integer> getMessageCountsForDocuments(String caseId) throws Exception {
        ArchiveFileBean caseContext = this.caseFacade.find(caseId);
        if (caseContext == null) {
            log.error("message counts requested for an invalid case id: " + caseId);
            throw new Exception("Akte mit ID " + caseId + " kann nicht gefunden werden!");
        }

        SecurityUtils.checkGroupsForCase(
            context.getCallerPrincipal().getName(),
            caseContext,
            this.securityFacade,
            this.caseGroupsFacade.findByCase(caseContext)
        );

        return new HashMap<>(this.messageFacade.countByDocumentForCase(caseContext));
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<InstantMessage> getMessagesForDocument(String documentId) throws Exception {
        ArchiveFileDocumentsBean doc = this.docFacade.find(documentId);
        if (doc == null) {
            log.error("messages requested for an invalid document id: " + documentId);
            throw new Exception("Dokument mit ID " + documentId + " kann nicht gefunden werden!");
        }

        SecurityUtils.checkGroupsForCase(
            context.getCallerPrincipal().getName(),
            doc.getArchiveFileKey(),
            this.securityFacade,
            this.caseGroupsFacade.findByCase(doc.getArchiveFileKey())
        );

        ArrayList<InstantMessage> messages = new ArrayList<>(this.messageFacade.findByDocumentContext(doc));
        messages.sort(Comparator.comparing(InstantMessage::getSent, Comparator.nullsFirst(Comparator.naturalOrder())));
        return messages;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<InstantMessage> getMessagesForCase(String caseId, boolean withOpenMentionsOnly) throws Exception {
        ArchiveFileBean caseContext = this.caseFacade.find(caseId);
        if (caseContext == null) {
            log.error("message requested for an invalid case id: " + caseId);
            throw new Exception("Akte mit ID " + caseId + " kann nicht gefunden werden!");
        }

        // check case access permissions
        SecurityUtils.checkGroupsForCase(
            context.getCallerPrincipal().getName(),
            caseContext,
            this.securityFacade,
            this.caseGroupsFacade.findByCase(caseContext)
        );

        List<InstantMessage> messages = this.messageFacade.findByCaseContext(caseContext);
        if (withOpenMentionsOnly) {
            ArrayList<InstantMessage> filtered = new ArrayList<>();
            for (InstantMessage m : messages) {
                if (m.hasOpenMentions()) {
                    filtered.add(m);
                }
            }
            return filtered;
        } else {
            return messages;
        }
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<InstantMessage> getMessagesWithOpenMentions(String principalId) throws Exception {
        List<InstantMessageMention> openMentions = this.mentionFacade.findOpen(principalId);
        ArrayList<InstantMessage> messages = new ArrayList<>();
        if (openMentions != null) {
            for (InstantMessageMention mention : openMentions) {
                messages.add(mention.getMessage());
            }
        }
        return this.filterMessagesByCaseAccess(messages);
    }
    
    @Override
    @RolesAllowed({"loginRole"})
    public List<InstantMessage> getMessagesWithOpenMentions(List principalIds) throws Exception {
        List<InstantMessageMention> openMentions = this.mentionFacade.findOpen(principalIds);
        ArrayList<InstantMessage> messages = new ArrayList<>();
        ArrayList<String> addedMsgIds=new ArrayList<>();
        if (openMentions != null) {
            for (InstantMessageMention mention : openMentions) {
                InstantMessage msg=mention.getMessage();
                if(!addedMsgIds.contains(msg.getId())) {
                    messages.add(msg);
                    addedMsgIds.add(msg.getId());
                }
            }
        }
        return this.filterMessagesByCaseAccess(messages);
    }

    @Override
    @RolesAllowed({"loginRole"})
    public boolean markAllMentionsDone(List<String> messageIds, boolean skipNotifications) throws Exception {
        if (messageIds == null) {
            messageIds = new ArrayList<>();
        }

        for (String messageId : messageIds) {
            InstantMessage m = this.messageFacade.find(messageId);
            if (m != null) {
                for (InstantMessageMention mention : m.getMentions()) {
                    if (!mention.isDone()) {
                        this.markMentionDone(mention.getId(), true, skipNotifications);
                    }
                }
            }
        }

        return true;

    }

    @Override
    @RolesAllowed({"loginRole"})
    public boolean markMentionDone(String mentionId, boolean done) throws Exception {
        return this.markMentionDone(mentionId, done, false);
    }

    @Override
    @RolesAllowed({"loginRole"})
    public boolean markMentionDone(String mentionId, boolean done, boolean skipNotification) throws Exception {

        InstantMessageMention m = this.mentionFacade.find(mentionId);
        if (m == null) {
            throw new Exception("Erwähung mit ID '" + mentionId + "' existiert nicht!");
        }
        if (m.getMessage() != null) {
            this.checkCaseAccess(m.getMessage().getCaseContext());
        }

        m.setDone(done);
        Date statusChanged = new Date();
        m.setStatusChanged(statusChanged);
        this.mentionFacade.edit(m);

        this.singleton.setLatestInstantMessageStatusUpdated(statusChanged.getTime());

        if (!skipNotification) {
            if (m.getPrincipal() != null && m.getMessage().getSender() != null && !(m.getPrincipal().equals(m.getMessage().getSender()))) {
                // only notify if a user other than the sender marked the mention as done
                AppUserBean notifyTo = this.systemManagement.getUser(m.getMessage().getSender());
                if (notifyTo != null) {
                    boolean notificationEnabled = notifyTo.getSettingAsBoolean(UserSettingsKeys.NOTIFICATION_EVENT_INSTANTMESSAGEMENTION_DONE, true);
                    if (notificationEnabled && notifyTo.getEmail() != null) {
                        OutgoingMailRequest omr = new OutgoingMailRequest();
                        omr.setTo(notifyTo.getEmail());
                        omr.setSubject("Deine Nachricht wurde als erledigt markiert");
                        omr.setMainCaption("Deine Nachricht an eine andere Person wurde als erledigt markiert");
                        omr.setSubCaption(m.getPrincipal() + " hat die folgende Nachricht vom " + dfDate.format(m.getMessage().getSent()) + " um " + dfTime.format(m.getMessage().getSent()) + " als erledigt markiert:");
                        StringBuilder body = new StringBuilder();
                        body.append("\"").append(m.getMessage().getContent()).append("\"\n");
                        if (m.getMessage().getCaseContext() != null) {
                            body.append("\nAkte: ").append(m.getMessage().getCaseContext().getFileNumber()).append(" ").append(m.getMessage().getCaseContext().getName());
                        }
                        if (m.getMessage().getDocumentContext() != null) {
                            body.append("\nDokument: ").append(m.getMessage().getDocumentContext().getName());
                        }
                        omr.setBodyContent(body.toString());
                        this.publishOutgoingMailRequest(omr);
                    }
                }
            }
        }

        return true;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public InstantMessage getMessage(String id) throws Exception {
        InstantMessage m = this.messageFacade.find(id);
        if (m != null) {
            this.checkCaseAccess(m.getCaseContext());
        }
        return m;
    }

    /**
     * Throws if the caller may not access the given case. Messages without case context are not restricted.
     */
    private void checkCaseAccess(ArchiveFileBean caseContext) throws Exception {
        if (caseContext == null) {
            return;
        }
        SecurityUtils.checkGroupsForCase(
            context.getCallerPrincipal().getName(),
            caseContext,
            this.securityFacade,
            this.caseGroupsFacade.findByCase(caseContext)
        );
    }

    /**
     * Checks case access for many messages of the caller. The caller's groups are loaded lazily,
     * only once a message of a protected case is encountered, and results are cached per case.
     */
    private class CaseAccessFilter {

        private List<Group> userGroups = null;
        private final Map<String, Boolean> caseAccessCache = new HashMap<>();

        private List<Group> getUserGroups() {
            if (this.userGroups == null) {
                String principalId = context.getCallerPrincipal().getName();
                try {
                    this.userGroups = securityFacade.getGroupsForUser(principalId);
                } catch (Throwable t) {
                    log.error("Unable to determine groups for user " + principalId, t);
                    this.userGroups = new ArrayList<>();
                }
            }
            return this.userGroups;
        }

        private boolean hasAccess(InstantMessage m) {
            if (m == null) {
                return false;
            }
            ArchiveFileBean caseContext = m.getCaseContext();
            if (caseContext == null || caseContext.getGroup() == null) {
                // no case context or unprotected case
                return true;
            }
            return this.caseAccessCache.computeIfAbsent(caseContext.getId(), id -> SecurityUtils.checkGroupsForCase(this.getUserGroups(), caseContext, caseGroupsFacade));
        }
    }

    /**
     * Removes all messages that belong to a case the caller may not access.
     */
    private List<InstantMessage> filterMessagesByCaseAccess(List<InstantMessage> messages) {
        CaseAccessFilter filter = new CaseAccessFilter();
        ArrayList<InstantMessage> result = new ArrayList<>();
        for (InstantMessage m : messages) {
            if (filter.hasAccess(m)) {
                result.add(m);
            }
        }
        return result;
    }

    /**
     * Removes all mentions whose message belongs to a case the caller may not access.
     */
    private List<InstantMessageMention> filterMentionsByCaseAccess(List<InstantMessageMention> mentions) {
        if (mentions == null) {
            return null;
        }
        CaseAccessFilter filter = new CaseAccessFilter();
        ArrayList<InstantMessageMention> result = new ArrayList<>();
        for (InstantMessageMention mention : mentions) {
            if (filter.hasAccess(mention.getMessage())) {
                result.add(mention);
            }
        }
        return result;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<InstantMessageMention> getOpenMentions() throws Exception {
        List<InstantMessageMention> open = this.filterMentionsByCaseAccess(this.mentionFacade.findOpen(this.context.getCallerPrincipal().getName()));
        if (open == null) {
            return new ArrayList<>();
        }
        open.sort(Comparator.comparing((InstantMessageMention m) -> m.getMessage().getSent(), Comparator.nullsFirst(Comparator.naturalOrder())).reversed());
        return open;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<InstantMessage> getSentMessagesWithOpenMentions(Date since) throws Exception {
        String principalId = this.context.getCallerPrincipal().getName();
        CaseAccessFilter filter = new CaseAccessFilter();
        List<InstantMessage> result = new ArrayList<>();
        for (InstantMessage m : this.messageFacade.findSentWithOpenMentions(principalId, since)) {
            InstantMessageMention own = m.getMentionFor(principalId);
            if ((own == null || own.isDone()) && filter.hasAccess(m)) {
                result.add(m);
            }
        }
        return result;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public int getNumberOfOpenMentions() throws Exception {
        List<InstantMessageMention> open = this.mentionFacade.findOpen();
        int openCount = 0;
        if (open != null) {
            openCount = open.size();
        }
        return openCount;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public int getNumberOfOpenMentions(String principalId) throws Exception {
        List<InstantMessageMention> open = this.mentionFacade.findOpen(principalId);
        int openCount = 0;
        if (open != null) {
            openCount = open.size();
        }
        return openCount;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<InstantMessageMention> getUpdatedMentionsSince(Date since) throws Exception {
        // only query the database if mentions are requested 
        if (this.singleton.getLatestInstantMessageStatusUpdated() < 0) {
            // after server startup
            List<InstantMessageMention> mentions = this.mentionFacade.findSince(since);
            if (mentions != null && !mentions.isEmpty()) {
                this.singleton.setLatestInstantMessageStatusUpdated(mentions.get(mentions.size() - 1).getStatusChanged().getTime());
            } else {
                this.singleton.setLatestInstantMessageStatusUpdated(since.getTime());
            }
            return this.filterMentionsByCaseAccess(mentions);
        } else if (since.getTime() < this.singleton.getLatestInstantMessageStatusUpdated()) {
            // new message have been received
            List<InstantMessageMention> mentions = this.mentionFacade.findSince(since);
            if (mentions != null && !mentions.isEmpty()) {
                this.singleton.setLatestInstantMessageStatusUpdated(mentions.get(mentions.size() - 1).getStatusChanged().getTime());
            } else {
                this.singleton.setLatestInstantMessageStatusUpdated(since.getTime());
            }
            return this.filterMentionsByCaseAccess(mentions);
        } else {
            return null;
        }
    }

}
