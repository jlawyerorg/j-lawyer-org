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
package org.jlawyer.io.rest.v8;

import com.jdimension.jlawyer.persistence.InstantMessage;
import com.jdimension.jlawyer.persistence.InstantMessageMention;
import com.jdimension.jlawyer.persistence.MailboxSetup;
import com.jdimension.jlawyer.server.constants.MonitoringConstants;
import com.jdimension.jlawyer.services.EmailServiceLocal;
import com.jdimension.jlawyer.services.MessagingServiceLocal;
import com.jdimension.jlawyer.services.SecurityServiceLocal;
import com.jdimension.jlawyer.services.SingletonServiceLocal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import javax.annotation.security.RolesAllowed;
import javax.ejb.Stateless;
import javax.naming.InitialContext;
import javax.ws.rs.Consumes;
import javax.ws.rs.DefaultValue;
import javax.ws.rs.GET;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.SecurityContext;
import org.jboss.logging.Logger;
import org.jlawyer.io.rest.tools.RestErrorResponses;
import org.jlawyer.io.rest.v8.pojo.RestfulNotificationsV8;
import org.jlawyer.io.rest.v8.pojo.RestfulOpenMentionV8;
import org.jlawyer.io.rest.v8.pojo.RestfulSentMentionsV8;

/**
 * Status values for the indicators of the web client, meant to be polled: everything is read from
 * server memory or with a small query, no mail server or other external system is contacted.
 */
@Stateless
@Path("/v8/notifications")
@Consumes({"application/json"})
@Produces({"application/json"})
@io.swagger.annotations.Api(tags = {"Notifications"})
public class NotificationsEndpointV8 implements NotificationsEndpointLocalV8 {

    private static final Logger log = Logger.getLogger(NotificationsEndpointV8.class.getName());

    private static final String LOOKUP_EMAIL = "java:global/j-lawyer-server/j-lawyer-server-ejb/EmailService!com.jdimension.jlawyer.services.EmailServiceLocal";
    private static final String LOOKUP_SECURITY = "java:global/j-lawyer-server/j-lawyer-server-ejb/SecurityService!com.jdimension.jlawyer.services.SecurityServiceLocal";
    private static final String LOOKUP_MESSAGING = "java:global/j-lawyer-server/j-lawyer-server-ejb/MessagingService!com.jdimension.jlawyer.services.MessagingServiceLocal";
    private static final String LOOKUP_SINGLETON = "java:global/j-lawyer-server/j-lawyer-server-ejb/SingletonService!com.jdimension.jlawyer.services.SingletonServiceLocal";

    @Context
    SecurityContext securityContext;

    /**
     * Returns the unread messages in the inboxes of the caller's mailboxes, the caller's open
     * mentions and the overall status of the server monitoring. A part that can not be determined is
     * null, the others are returned nevertheless.
     *
     * @response 401 User not authorized
     * @response 403 User not authenticated
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value = "Returns unread mail counts, open mentions and the system status for the authenticated user", response = RestfulNotificationsV8.class)
    public Response getNotifications() {
        RestfulNotificationsV8 result = new RestfulNotificationsV8();
        try {
            InitialContext ic = new InitialContext();
            SecurityServiceLocal security = (SecurityServiceLocal) ic.lookup(LOOKUP_SECURITY);
            EmailServiceLocal email = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            List<String> mailboxIds = new ArrayList<>();
            List<MailboxSetup> mailboxes = security.getMailboxesForUser(securityContext.getUserPrincipal().getName());
            if (mailboxes != null) {
                for (MailboxSetup ms : mailboxes) {
                    mailboxIds.add(ms.getId());
                }
            }
            result.setInboxUnread(email.getInboxUnreadCounts(mailboxIds));
        } catch (Exception ex) {
            log.error("can not determine unread mail counts", ex);
        }
        try {
            MessagingServiceLocal messaging = (MessagingServiceLocal) new InitialContext().lookup(LOOKUP_MESSAGING);
            List<RestfulOpenMentionV8> mentions = new ArrayList<>();
            for (InstantMessageMention m : messaging.getOpenMentions()) {
                mentions.add(RestfulOpenMentionV8.fromMention(m));
            }
            result.setOpenMentions(mentions);
        } catch (Exception ex) {
            log.error("can not determine open mentions", ex);
        }
        try {
            SingletonServiceLocal singleton = (SingletonServiceLocal) new InitialContext().lookup(LOOKUP_SINGLETON);
            result.setSystemStatus(statusName(singleton.getSystemStatus()));
        } catch (Exception ex) {
            log.error("can not determine system status", ex);
        }
        return Response.ok(result).build();
    }

    /**
     * Returns the messages the caller sent within the last days that others have not completed yet,
     * newest first. Messages in which the caller has an open mention are not included.
     *
     * @param days age of the messages in days (1 to 3650)
     * @response 401 User not authorized
     * @response 403 User not authenticated
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/sent-mentions")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value = "Returns messages sent by the authenticated user with mentions others have not completed", response = RestfulSentMentionsV8.class, responseContainer = "List")
    public Response getSentMentions(@QueryParam("days") @DefaultValue("30") int days) {
        try {
            MessagingServiceLocal messaging = (MessagingServiceLocal) new InitialContext().lookup(LOOKUP_MESSAGING);
            long age = Math.max(1, Math.min(days, 3650)) * 86_400_000L;
            List<RestfulSentMentionsV8> result = new ArrayList<>();
            for (InstantMessage m : messaging.getSentMessagesWithOpenMentions(new Date(System.currentTimeMillis() - age))) {
                result.add(RestfulSentMentionsV8.fromMessage(m));
            }
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("can not determine sent messages with open mentions", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    private static String statusName(int level) {
        switch (level) {
            case MonitoringConstants.LEVEL_ERROR:
                return "error";
            case MonitoringConstants.LEVEL_WARNING:
                return "warning";
            default:
                return "normal";
        }
    }
}
