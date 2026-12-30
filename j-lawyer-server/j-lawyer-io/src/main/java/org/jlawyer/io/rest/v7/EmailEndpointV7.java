/*
 * Copyright (C) j-lawyer.org
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package org.jlawyer.io.rest.v7;
import org.jlawyer.io.rest.tools.RestErrorResponses;
import com.jdimension.jlawyer.services.CaseAccessDeniedException;

import com.jdimension.jlawyer.persistence.AddressBean;
import com.jdimension.jlawyer.persistence.ArchiveFileAddressesBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.MailboxSetup;
import com.jdimension.jlawyer.services.AddressServiceLocal;
import com.jdimension.jlawyer.services.ArchiveFileServiceLocal;
import com.jdimension.jlawyer.services.EmailServiceLocal;
import com.jdimension.jlawyer.services.Keyword;
import com.jdimension.jlawyer.services.MailAttachmentDTO;
import com.jdimension.jlawyer.services.MailFolderDTO;
import com.jdimension.jlawyer.services.MailMessageDTO;
import com.jdimension.jlawyer.services.SecurityServiceLocal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.security.RolesAllowed;
import javax.ejb.Stateless;
import javax.naming.InitialContext;
import javax.ws.rs.Consumes;
import javax.ws.rs.DELETE;
import javax.ws.rs.DefaultValue;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.PUT;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.SecurityContext;
import org.jboss.logging.Logger;
import org.jlawyer.io.rest.v7.pojo.RestfulAppendMailRequestV7;
import org.jlawyer.io.rest.v7.pojo.RestfulCaseSuggestionRequestV7;
import org.jlawyer.io.rest.v7.pojo.RestfulCaseSuggestionsV7;
import org.jlawyer.io.rest.v7.pojo.RestfulCreateFolderRequestV7;
import org.jlawyer.io.rest.v7.pojo.RestfulSuggestedCaseV7;
import org.jlawyer.io.rest.v7.pojo.RestfulSuggestedContactV7;
import org.jlawyer.io.rest.v7.pojo.RestfulMailAttachmentV7;
import org.jlawyer.io.rest.v7.pojo.RestfulMailFolderV7;
import org.jlawyer.io.rest.v7.pojo.RestfulMailMessageV7;
import org.jlawyer.io.rest.v7.pojo.RestfulMailboxV7;
import org.jlawyer.io.rest.v7.pojo.RestfulSendMailRequestV7;

@Stateless
@Path("/v7/email")
@Consumes({"application/json"})
@Produces({"application/json"})
@io.swagger.annotations.Api(tags={"Email"})
public class EmailEndpointV7 implements EmailEndpointLocalV7 {

    private static final Logger log = Logger.getLogger(EmailEndpointV7.class.getName());

    private static final String LOOKUP_EMAIL = "java:global/j-lawyer-server/j-lawyer-server-ejb/EmailService!com.jdimension.jlawyer.services.EmailServiceLocal";
    private static final String LOOKUP_SECURITY = "java:global/j-lawyer-server/j-lawyer-server-ejb/SecurityService!com.jdimension.jlawyer.services.SecurityServiceLocal";
    private static final String LOOKUP_CASES = "java:global/j-lawyer-server/j-lawyer-server-ejb/ArchiveFileService!com.jdimension.jlawyer.services.ArchiveFileServiceLocal";
    private static final String LOOKUP_ADDRESS = "java:global/j-lawyer-server/j-lawyer-server-ejb/AddressService!com.jdimension.jlawyer.services.AddressServiceLocal";

    /** Cap on the number of suggested cases collected, mirroring the desktop client's guard. */
    private static final int MAX_SUGGESTED_CASES = 50;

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
     * Returns all mailboxes accessible to the authenticated user.
     *
     * @response 401 User not authorized
     * @response 403 User not authenticated
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Returns all mailboxes accessible to the authenticated user.", response=org.jlawyer.io.rest.v7.pojo.RestfulMailboxV7.class, responseContainer="List")
    public Response listMailboxes() {
        try {
            InitialContext ic = new InitialContext();
            SecurityServiceLocal secService = (SecurityServiceLocal) ic.lookup(LOOKUP_SECURITY);

            String principal = securityContext.getUserPrincipal().getName();
            List<MailboxSetup> mailboxes = secService.getMailboxesForUser(principal);
            ArrayList<RestfulMailboxV7> result = new ArrayList<>();
            if (mailboxes != null) {
                for (MailboxSetup ms : mailboxes) {
                    result.add(RestfulMailboxV7.fromMailboxSetup(ms));
                }
            }
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("can not list mailboxes", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Returns all folders for the given mailbox. Two optional query parameters allow faster loading;
     * their defaults reproduce the legacy behaviour, so existing clients are unaffected.
     *
     * @param mailboxId mailbox ID
     * @param includeHidden when {@code false}, folders the user hid (and their descendants) are omitted (default {@code true})
     * @param includeCounts when {@code false}, per-folder unread/total counts are not computed and are
     *                      returned as {@code -1}; fetch them lazily via the counts endpoint (default {@code true})
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/folders")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Returns all folders for the given mailbox.", response=org.jlawyer.io.rest.v7.pojo.RestfulMailFolderV7.class, responseContainer="List")
    public Response listFolders(@PathParam("mailboxId") String mailboxId,
            @QueryParam("includeHidden") @DefaultValue("true") boolean includeHidden,
            @QueryParam("includeCounts") @DefaultValue("true") boolean includeCounts) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            List<MailFolderDTO> folders = emailService.listFolders(mailboxId, includeHidden, includeCounts);
            ArrayList<RestfulMailFolderV7> result = new ArrayList<>();
            if (folders != null) {
                for (MailFolderDTO f : folders) {
                    result.add(RestfulMailFolderV7.fromMailFolderDTO(f));
                }
            }
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("can not list folders for mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Returns the unread/total message counts for a single folder — for lazily filling in counts
     * after a fast {@code ?includeCounts=false} folder listing.
     *
     * @param mailboxId mailbox ID
     * @param folderId folder ID
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/folders/{folderId}/counts")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Returns unread/total counts for a single folder.", response=org.jlawyer.io.rest.v7.pojo.RestfulFolderCountsV7.class)
    public Response getFolderCounts(@PathParam("mailboxId") String mailboxId, @PathParam("folderId") String folderId) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }
            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            int[] counts = emailService.getFolderCounts(mailboxId, folderId);
            org.jlawyer.io.rest.v7.pojo.RestfulFolderCountsV7 result = new org.jlawyer.io.rest.v7.pojo.RestfulFolderCountsV7();
            result.setFolderId(folderId);
            result.setUnreadCount(counts[0]);
            result.setTotalCount(counts[1]);
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("can not get counts for folder " + folderId + " in mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Returns the folders the user explicitly hid (that still exist) — for an "unhide" management UI.
     *
     * @param mailboxId mailbox ID
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/hidden-folders")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Returns the folders hidden for the given mailbox.", response=org.jlawyer.io.rest.v7.pojo.RestfulMailFolderV7.class, responseContainer="List")
    public Response getHiddenFolders(@PathParam("mailboxId") String mailboxId) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }
            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            List<MailFolderDTO> folders = emailService.getHiddenFolders(mailboxId);
            ArrayList<RestfulMailFolderV7> result = new ArrayList<>();
            if (folders != null) {
                for (MailFolderDTO f : folders) {
                    result.add(RestfulMailFolderV7.fromMailFolderDTO(f));
                }
            }
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("can not list hidden folders for mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Hides or unhides a folder for the given mailbox.
     *
     * @param mailboxId mailbox ID
     * @param folderId folder ID
     * @param request whether the folder should be hidden
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @PUT
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Consumes(MediaType.APPLICATION_JSON)
    @Path("/mailboxes/{mailboxId}/folders/{folderId}/hidden")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Hides or unhides a folder for the given mailbox.")
    public Response setFolderHidden(@PathParam("mailboxId") String mailboxId, @PathParam("folderId") String folderId,
            @io.swagger.annotations.ApiParam org.jlawyer.io.rest.v7.pojo.RestfulSetHiddenRequestV7 request) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }
            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            emailService.setFolderHidden(mailboxId, folderId, request != null && request.isHidden());
            return Response.ok().build();
        } catch (Exception ex) {
            log.error("can not set hidden state for folder " + folderId + " in mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Creates a new folder in the given mailbox.
     *
     * @param mailboxId mailbox ID
     * @param request folder creation request with parentFolderId and folderName
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/folders")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Creates a new folder in the given mailbox.", response=org.jlawyer.io.rest.v7.pojo.RestfulMailFolderV7.class)
    public Response createFolder(@PathParam("mailboxId") String mailboxId, @io.swagger.annotations.ApiParam RestfulCreateFolderRequestV7 request) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            MailFolderDTO created = emailService.createFolder(mailboxId, request.getParentFolderId(), request.getFolderName());
            return Response.ok(RestfulMailFolderV7.fromMailFolderDTO(created)).build();
        } catch (Exception ex) {
            log.error("can not create folder in mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Deletes a folder from the given mailbox.
     *
     * @param mailboxId mailbox ID
     * @param folderId folder ID to delete
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @DELETE
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/folders/{folderId}")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Deletes a folder from the given mailbox.")
    public Response deleteFolder(@PathParam("mailboxId") String mailboxId, @PathParam("folderId") String folderId) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            emailService.deleteFolder(mailboxId, folderId);
            return Response.ok().build();
        } catch (Exception ex) {
            log.error("can not delete folder " + folderId + " in mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Empties the trash folder by permanently deleting all messages in it.
     *
     * @param mailboxId mailbox ID
     * @param folderId trash folder ID
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @DELETE
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/folders/{folderId}/trash")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Empties the trash folder by permanently deleting all messages in it.")
    public Response emptyTrash(@PathParam("mailboxId") String mailboxId, @PathParam("folderId") String folderId) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            emailService.emptyTrash(mailboxId, folderId);
            return Response.ok().build();
        } catch (Exception ex) {
            log.error("can not empty trash in mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Lists messages in a folder with pagination and optional filtering.
     *
     * @param mailboxId mailbox ID
     * @param folderId folder ID
     * @param top maximum number of messages to return (default 50)
     * @param offset number of messages to skip (default 0)
     * @param sinceDate only return messages after this date (ISO 8601 format, e.g. 2024-01-15)
     * @param unreadOnly if true, only return unread messages
     * @param search search term to filter by subject, from, to, body
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/folders/{folderId}/messages")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Lists messages in a folder with pagination and optional filtering.", response=org.jlawyer.io.rest.v7.pojo.RestfulMailMessageV7.class, responseContainer="List")
    public Response listMessages(@PathParam("mailboxId") String mailboxId,
            @PathParam("folderId") String folderId,
            @QueryParam("top") @DefaultValue("50") int top,
            @QueryParam("offset") @DefaultValue("0") int offset,
            @QueryParam("sinceDate") @DefaultValue("") String sinceDate,
            @QueryParam("unreadOnly") @DefaultValue("false") boolean unreadOnly,
            @QueryParam("search") @DefaultValue("") String search) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);

            Date since = null;
            if (sinceDate != null && !sinceDate.isEmpty()) {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
                since = sdf.parse(sinceDate);
            }

            List<MailMessageDTO> messages;
            if (search != null && !search.isEmpty()) {
                messages = emailService.listMessages(mailboxId, folderId, top, offset, since, unreadOnly, search);
            } else if (since != null || unreadOnly) {
                messages = emailService.listMessages(mailboxId, folderId, top, offset, since, unreadOnly);
            } else {
                messages = emailService.listMessages(mailboxId, folderId, top, offset);
            }

            ArrayList<RestfulMailMessageV7> result = new ArrayList<>();
            if (messages != null) {
                for (MailMessageDTO m : messages) {
                    result.add(RestfulMailMessageV7.fromMailMessageDTO(m));
                }
            }
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("can not list messages in folder " + folderId + " of mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Retrieves a full message by its opaque reference.
     *
     * @param mailboxId mailbox ID
     * @param messageRef opaque message reference
     * @param includeAttachments if true, include attachment metadata in response
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/messages/{messageRef}")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Retrieves a full message by its opaque reference.", response=org.jlawyer.io.rest.v7.pojo.RestfulMailMessageV7.class)
    public Response getMessage(@PathParam("mailboxId") String mailboxId,
            @PathParam("messageRef") String messageRef,
            @QueryParam("includeAttachments") @DefaultValue("false") boolean includeAttachments) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            MailMessageDTO msg = emailService.getMessage(mailboxId, messageRef, includeAttachments);
            return Response.ok(RestfulMailMessageV7.fromMailMessageDTO(msg)).build();
        } catch (Exception ex) {
            log.error("can not get message " + messageRef + " from mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Deletes a message.
     *
     * @param mailboxId mailbox ID
     * @param messageRef opaque message reference
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @DELETE
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/messages/{messageRef}")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Deletes a message.")
    public Response deleteMessage(@PathParam("mailboxId") String mailboxId, @PathParam("messageRef") String messageRef) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            emailService.deleteMessage(mailboxId, messageRef);
            return Response.ok().build();
        } catch (Exception ex) {
            log.error("can not delete message " + messageRef + " from mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Moves a message to another folder.
     *
     * @param mailboxId mailbox ID
     * @param messageRef opaque message reference
     * @param targetFolderId target folder ID (as query parameter)
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @PUT
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/messages/{messageRef}/move")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Moves a message to another folder.")
    public Response moveMessage(@PathParam("mailboxId") String mailboxId,
            @PathParam("messageRef") String messageRef,
            @QueryParam("targetFolderId") String targetFolderId) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            emailService.moveMessage(mailboxId, messageRef, targetFolderId);
            return Response.ok().build();
        } catch (Exception ex) {
            log.error("can not move message " + messageRef + " in mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Marks a message as read or unread.
     *
     * @param mailboxId mailbox ID
     * @param messageRef opaque message reference
     * @param read true to mark as read, false to mark as unread
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @PUT
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/messages/{messageRef}/read")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Marks a message as read or unread.")
    public Response markAsRead(@PathParam("mailboxId") String mailboxId,
            @PathParam("messageRef") String messageRef,
            @QueryParam("read") @DefaultValue("true") boolean read) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            emailService.markAsRead(mailboxId, messageRef, read);
            return Response.ok().build();
        } catch (Exception ex) {
            log.error("can not mark message " + messageRef + " as read=" + read + " in mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Downloads a message as RFC 822 EML file.
     *
     * @param mailboxId mailbox ID
     * @param messageRef opaque message reference
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @GET
    @Produces("message/rfc822")
    @Path("/mailboxes/{mailboxId}/messages/{messageRef}/eml")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Downloads a message as RFC 822 EML file.", response=byte[].class)
    public Response getMessageAsEml(@PathParam("mailboxId") String mailboxId, @PathParam("messageRef") String messageRef) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            byte[] eml = emailService.getMessageAsEml(mailboxId, messageRef);
            return Response.ok(eml, "message/rfc822")
                    .header("Content-Disposition", "attachment; filename=\"message.eml\"")
                    .build();
        } catch (Exception ex) {
            log.error("can not get EML for message " + messageRef + " from mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Downloads an attachment. Returns JSON with Base64-encoded content by default,
     * or raw binary if Accept header is application/octet-stream.
     *
     * @param mailboxId mailbox ID
     * @param messageRef opaque message reference
     * @param attachmentId attachment ID as returned with the message; for IMAP mailboxes, the attachment name is accepted as well and yields the first attachment with that name
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @GET
    @Produces({MediaType.APPLICATION_JSON + ";charset=utf-8", MediaType.APPLICATION_OCTET_STREAM})
    @Path("/mailboxes/{mailboxId}/messages/{messageRef}/attachments/{attachmentId}")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Downloads an attachment. Returns JSON with Base64-encoded content by default, or raw binary if Accept header is application/octet-stream.", response=org.jlawyer.io.rest.v7.pojo.RestfulMailAttachmentV7.class)
    public Response getAttachment(@PathParam("mailboxId") String mailboxId,
            @PathParam("messageRef") String messageRef,
            @PathParam("attachmentId") String attachmentId) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            MailAttachmentDTO att = emailService.getAttachmentContent(mailboxId, messageRef, attachmentId);

            RestfulMailAttachmentV7 result = RestfulMailAttachmentV7.fromMailAttachmentDTO(att);
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("can not get attachment " + attachmentId + " for message " + messageRef + " in mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Sends an email through the mailbox's configured backend.
     *
     * @param mailboxId mailbox ID
     * @param request send mail request with recipients, subject, body, attachments
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/send")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Sends an email through the mailbox's configured backend.")
    public Response sendMail(@PathParam("mailboxId") String mailboxId, @io.swagger.annotations.ApiParam RestfulSendMailRequestV7 request) {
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

            emailService.sendMail(mailboxId,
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

            return Response.ok().build();
        } catch (Exception ex) {
            log.error("can not send mail via mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Computes case suggestions for an opened email from its subject, body and sender. Reproduces
     * the desktop client's heuristic server-side (own/foreign file numbers found in subject/body,
     * plus cases linked to contacts matching the sender) and additionally extracts phone numbers.
     * All returned cases are access-controlled for the authenticated user.
     *
     * @param mailboxId mailbox ID (used to authorize the caller)
     * @param request the email's subject, body and from header
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/case-suggestions")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Suggests cases, contacts and phone numbers for an opened email.", response=RestfulCaseSuggestionsV7.class)
    public Response caseSuggestions(@PathParam("mailboxId") String mailboxId, @io.swagger.annotations.ApiParam RestfulCaseSuggestionRequestV7 request) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            ArchiveFileServiceLocal cases = (ArchiveFileServiceLocal) ic.lookup(LOOKUP_CASES);
            AddressServiceLocal addresses = (AddressServiceLocal) ic.lookup(LOOKUP_ADDRESS);

            String subject = request.getSubject() != null ? request.getSubject().toLowerCase() : "";
            String bodyRaw = request.getBody() != null ? request.getBody() : "";
            String body = bodyRaw.toLowerCase();

            RestfulCaseSuggestionsV7 result = new RestfulCaseSuggestionsV7();

            // Parse the sender: "Name <mail@host>" or a bare address.
            String from = request.getFrom() != null ? request.getFrom() : "";
            String senderName = "";
            String senderEmail = from.trim();
            if (from.contains("<") && from.contains(">")) {
                senderEmail = from.substring(from.indexOf('<') + 1, from.indexOf('>')).trim();
                senderName = from.substring(0, from.indexOf('<')).trim();
            }
            result.setSenderName(senderName);
            result.setSenderEmail(senderEmail);

            // Phone numbers from the body.
            List<String> phoneNumbers = new ArrayList<>();
            try {
                Collection<Keyword> keywords = cases.extractKeywordsFromText(bodyRaw);
                if (keywords != null) {
                    for (Keyword w : keywords) {
                        if (w.getType() == Keyword.TYPE_PHONENR && w.getValue() != null && !phoneNumbers.contains(w.getValue())) {
                            phoneNumbers.add(w.getValue());
                        }
                    }
                }
            } catch (Throwable t) {
                log.warn("could not extract keywords from email body", t);
            }
            result.setPhoneNumbers(phoneNumbers);

            // Collect suggested cases, de-duplicated by id; ACL is enforced by the service methods.
            Map<String, RestfulSuggestedCaseV7> byId = new LinkedHashMap<>();

            // 1) own file numbers appearing in subject/body
            for (String fn : cases.getAllArchiveFileNumbers(true)) {
                if (fn == null || fn.isEmpty()) {
                    continue;
                }
                String fnLower = fn.toLowerCase();
                if (subject.contains(fnLower) || body.contains(fnLower)) {
                    try {
                        addCase(byId, cases.getArchiveFileByFileNumber(fn), "subjectBody");
                    } catch (CaseAccessDeniedException denied) {
                        // a case the user may not see - skip it instead of failing the whole request
                    }
                }
                if (byId.size() >= MAX_SUGGESTED_CASES) {
                    break;
                }
            }

            // 2) foreign/referenced file numbers appearing in subject/body
            for (String fn : cases.getAllReferencedFileNumbers(5, true)) {
                if (fn == null || fn.isEmpty()) {
                    continue;
                }
                String fnLower = fn.toLowerCase();
                if (subject.contains(fnLower) || body.contains(fnLower)) {
                    List<ArchiveFileAddressesBean> refs = cases.getArchiveFileAddressesByReference(fn);
                    if (refs != null) {
                        for (ArchiveFileAddressesBean aab : refs) {
                            addCase(byId, aab.getArchiveFileKey(), "reference");
                        }
                    }
                }
                if (byId.size() >= MAX_SUGGESTED_CASES) {
                    break;
                }
            }

            // 3) sender -> matching contacts -> their cases
            List<RestfulSuggestedContactV7> contacts = new ArrayList<>();
            if (!senderEmail.isEmpty()) {
                AddressBean[] hits = addresses.searchSimple(senderEmail);
                if (hits != null) {
                    Set<String> seenContacts = new HashSet<>();
                    for (AddressBean h : hits) {
                        if (h == null || h.getId() == null || !seenContacts.add(h.getId())) {
                            continue;
                        }
                        RestfulSuggestedContactV7 c = new RestfulSuggestedContactV7();
                        c.setId(h.getId());
                        c.setDisplayName(contactDisplayName(h));
                        c.setEmail(h.getEmail());
                        contacts.add(c);

                        Collection<?> caseCol = cases.getArchiveFileAddressesForAddress(h.getId());
                        if (caseCol != null) {
                            for (Object o : caseCol) {
                                addCase(byId, ((ArchiveFileAddressesBean) o).getArchiveFileKey(), "sender");
                            }
                        }
                        if (byId.size() >= MAX_SUGGESTED_CASES) {
                            break;
                        }
                    }
                }
            }
            result.setContacts(contacts);
            result.setSuggestedCases(new ArrayList<>(byId.values()));

            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("can not compute case suggestions for mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /** Adds a case to the deduplicated suggestion map (first source wins; null/duplicate ignored). */
    private static void addCase(Map<String, RestfulSuggestedCaseV7> byId, ArchiveFileBean a, String source) {
        if (a == null || a.getId() == null || byId.containsKey(a.getId())) {
            return;
        }
        RestfulSuggestedCaseV7 c = new RestfulSuggestedCaseV7();
        c.setId(a.getId());
        c.setFileNumber(a.getFileNumber());
        c.setName(a.getName());
        c.setReason(a.getReason());
        c.setArchived(a.isArchived());
        c.setSource(source);
        byId.put(a.getId(), c);
    }

    /** Builds a readable contact label: "Firstname Name (Company)", or the company/name alone. */
    private static String contactDisplayName(AddressBean h) {
        String company = h.getCompany() != null ? h.getCompany().trim() : "";
        String person = ((h.getFirstName() != null ? h.getFirstName() : "") + " "
                + (h.getName() != null ? h.getName() : "")).trim();
        if (person.isEmpty()) {
            return company;
        }
        return company.isEmpty() ? person : person + " (" + company + ")";
    }

    /**
     * Appends a message to a specific folder (e.g. Sent, Drafts).
     *
     * @param mailboxId mailbox ID
     * @param folderId target folder ID
     * @param request message data to append
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/folders/{folderId}/append")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Appends a message to a specific folder (e.g. Sent, Drafts).")
    public Response appendToFolder(@PathParam("mailboxId") String mailboxId, @PathParam("folderId") String folderId, @io.swagger.annotations.ApiParam RestfulAppendMailRequestV7 request) {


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

            emailService.appendToFolder(mailboxId,
                    folderId,
                    request.getTo(),
                    request.getCc(),
                    request.getBcc(),
                    request.getSubject(),
                    request.getBody(),
                    request.getContentType(),
                    attachments,
                    request.isMarkAsRead());

            return Response.ok().build();
        } catch (Exception ex) {
            log.error("can not append message to folder " + folderId + " in mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Tests the connection to a mailbox.
     *
     * @param mailboxId mailbox ID
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/test")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Tests the connection to a mailbox.", response=String.class)
    public Response testConnection(@PathParam("mailboxId") String mailboxId) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            String error = emailService.testConnection(mailboxId);
            if (error == null) {
                return Response.ok("{\"success\":true}").build();
            } else {
                return Response.ok("{\"success\":false,\"error\":\"" + error.replace("\"", "\\\"") + "\"}").build();
            }
        } catch (Exception ex) {
            log.error("can not test connection for mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Invalidates all server-side caches for the given mailbox.
     *
     * @param mailboxId mailbox ID
     * @response 401 User not authorized
     * @response 403 User not authenticated / no mailbox access
     */
    @Override
    @DELETE
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/mailboxes/{mailboxId}/cache")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value="Invalidates all server-side caches for the given mailbox.")
    public Response invalidateCaches(@PathParam("mailboxId") String mailboxId) {
        try {
            InitialContext ic = new InitialContext();
            if (!hasMailboxAccess(ic, mailboxId)) {
                return Response.status(Response.Status.FORBIDDEN).build();
            }

            EmailServiceLocal emailService = (EmailServiceLocal) ic.lookup(LOOKUP_EMAIL);
            emailService.invalidateCaches(mailboxId);
            return Response.ok().build();
        } catch (Exception ex) {
            log.error("can not invalidate caches for mailbox " + mailboxId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }
}
