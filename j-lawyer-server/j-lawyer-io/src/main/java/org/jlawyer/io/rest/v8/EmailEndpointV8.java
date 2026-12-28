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

import com.jdimension.jlawyer.persistence.MailboxSetup;
import com.jdimension.jlawyer.services.EmailServiceLocal;
import com.jdimension.jlawyer.services.MailAttachmentDTO;
import com.jdimension.jlawyer.services.SecurityServiceLocal;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javax.annotation.security.RolesAllowed;
import javax.ejb.Stateless;
import javax.naming.InitialContext;
import javax.ws.rs.Consumes;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.SecurityContext;
import org.jboss.logging.Logger;
import org.jlawyer.io.rest.tools.RestErrorResponses;
import org.jlawyer.io.rest.v7.pojo.RestfulMailAttachmentV7;
import org.jlawyer.io.rest.v7.pojo.RestfulSendMailRequestV7;
import org.jlawyer.io.rest.v8.pojo.RestfulSentMailV8;

/**
 * Email operations added in v8. Complements /v7/email; all v7 endpoints remain unchanged.
 */
@Stateless
@Path("/v8/email")
@Consumes({"application/json"})
@Produces({"application/json"})
@io.swagger.annotations.Api(tags = {"Email"})
public class EmailEndpointV8 implements EmailEndpointLocalV8 {

    private static final Logger log = Logger.getLogger(EmailEndpointV8.class.getName());

    private static final String LOOKUP_EMAIL = "java:global/j-lawyer-server/j-lawyer-server-ejb/EmailService!com.jdimension.jlawyer.services.EmailServiceLocal";
    private static final String LOOKUP_SECURITY = "java:global/j-lawyer-server/j-lawyer-server-ejb/SecurityService!com.jdimension.jlawyer.services.SecurityServiceLocal";

    @Context
    private SecurityContext securityContext;

    private boolean hasMailboxAccess(InitialContext ic, String mailboxId) throws Exception {
        // administrators may use every configured mailbox, even if it is not assigned to them
        if (securityContext.isUserInRole("adminRole")) {
            return true;
        }
        SecurityServiceLocal secService = (SecurityServiceLocal) ic.lookup(LOOKUP_SECURITY);
        String principal = securityContext.getUserPrincipal().getName();
        List<MailboxSetup> mailboxes = secService.getMailboxesForUser(principal);
        if (mailboxes != null) {
            for (MailboxSetup ms : mailboxes) {
                if (ms.getId().equals(mailboxId)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Sends an email exactly like POST /v7/email/mailboxes/{mailboxId}/send and returns the sent
     * message as Base64-encoded RFC 822 bytes, so that the client can file it into a case as it
     * went out (desktop: "Ablegen in Akte" when sending). If sending fails, nothing is returned.
     *
     * @param mailboxId mailbox ID
     * @param request send mail request with recipients, subject, body, attachments
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/send-and-return")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value = "Sends an email and returns the sent message as Base64-encoded .eml.", response = RestfulSentMailV8.class)
    public Response sendMailAndReturn(@PathParam("mailboxId") String mailboxId, @io.swagger.annotations.ApiParam RestfulSendMailRequestV7 request) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);

            List<MailAttachmentDTO> attachments = new ArrayList<>();
            if (request.getAttachments() != null) {
                for (RestfulMailAttachmentV7 ra : request.getAttachments()) {
                    attachments.add(ra.toMailAttachmentDTO());
                }
            }

            byte[] eml = emailService.sendMailReturningEml(mailboxId,
                    request.getTo(),
                    request.getCc(),
                    request.getBcc(),
                    request.getSubject(),
                    request.getBody(),
                    request.getContentType(),
                    attachments,
                    request.getPriority(),
                    request.isReadReceipt(),
                    request.isDeliveryReceipt(),
                    request.getInReplyTo(),
                    request.getReferences());

            RestfulSentMailV8 result = new RestfulSentMailV8();
            result.setEmlBase64(eml == null ? "" : Base64.getEncoder().encodeToString(eml));
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("can not send mail via mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }
}
