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
package org.jlawyer.io.rest.tools;

import com.jdimension.jlawyer.services.CaseAccessDeniedException;
import com.jdimension.jlawyer.services.ResourceNotFoundException;
import com.jdimension.jlawyer.services.InvalidRequestException;
import javax.ejb.EJBAccessException;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

/**
 * Builds the uniform error payload that REST endpoints return on failure. The message is passed
 * through <b>unmodified</b> (including the cause chain): the REST layer sits on the same EJB layer as
 * the Swing client, which already surfaces these exception messages to authenticated users — so
 * returning them to REST clients is no additional disclosure, just parity.
 *
 * <p>The status is a genuine HTTP error derived from the exception type (see
 * {@link #statusFor(Throwable)}): 403 if the user may not access the case or lacks a role, 404 if
 * the requested entity does not exist, 500 for everything else. Status-code-driven clients (the
 * generated mobile Dio client, the Angular {@code HttpClient}, curl, RESTEasy proxies) therefore keep
 * treating the call as failed and never deserialize this body into a success type. It is
 * intentionally shaped differently from any 2xx response:
 * {@code {"status":<code>,"error":"<ExceptionType>","message":"<message + cause chain>"}}.</p>
 */
public final class RestErrorResponses {

    private static final String JSON = MediaType.APPLICATION_JSON + ";charset=utf-8";
    private static final int MAX_CAUSES = 10;

    private RestErrorResponses() {
    }

    /**
     * An error response carrying the (unsanitized) exception detail as a JSON error envelope. Despite
     * its name the status follows the exception type (403 / 404 / 500), see {@link #statusFor(Throwable)}.
     * Kept under this name because every endpoint's catch block already calls it.
     */
    public static Response serverError(Throwable t) {
        return fromException(t);
    }

    /** An error response for the given throwable, status according to {@link #statusFor(Throwable)}. */
    public static Response fromException(Throwable t) {
        int status = statusFor(t);
        return Response.status(status)
                .entity(body(status, t))
                .type(JSON)
                .build();
    }

    /** A 404 response with the given message, for endpoints whose lookup returned nothing. */
    public static Response notFound(String message) {
        return fromException(new ResourceNotFoundException(message));
    }

    /**
     * Maps an exception to its HTTP status by walking the cause chain: a denied case access
     * ({@link CaseAccessDeniedException}) or a missing role ({@link EJBAccessException}) gives 403, a
     * missing entity ({@link ResourceNotFoundException}) gives 404, a request the data model does not
     * allow ({@link InvalidRequestException}) gives 400, anything else 500.
     */
    public static int statusFor(Throwable t) {
        Throwable c = t;
        int guard = 0;
        while (c != null && guard++ < MAX_CAUSES) {
            if (c instanceof CaseAccessDeniedException || c instanceof EJBAccessException) {
                return Response.Status.FORBIDDEN.getStatusCode();
            }
            if (c instanceof ResourceNotFoundException) {
                return Response.Status.NOT_FOUND.getStatusCode();
            }
            if (c instanceof InvalidRequestException) {
                return Response.Status.BAD_REQUEST.getStatusCode();
            }
            c = c.getCause();
        }
        return Response.Status.INTERNAL_SERVER_ERROR.getStatusCode();
    }

    /** The JSON error envelope for the given throwable with status 500, with its full cause chain. */
    public static String body(Throwable t) {
        return body(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), t);
    }

    /** The JSON error envelope for the given status and throwable, with its full cause chain. */
    public static String body(int status, Throwable t) {
        if (t == null) {
            return "{\"status\":" + status + ",\"error\":\"Error\",\"message\":\"\"}";
        }
        String type = t.getClass().getSimpleName();
        StringBuilder msg = new StringBuilder();
        Throwable c = t;
        int guard = 0;
        while (c != null && guard++ < MAX_CAUSES) {
            if (msg.length() > 0) {
                msg.append(" | caused by ");
            }
            msg.append(c.getClass().getSimpleName());
            if (c.getMessage() != null) {
                msg.append(": ").append(c.getMessage());
            }
            c = c.getCause();
        }
        return "{\"status\":" + status + ",\"error\":\"" + esc(type) + "\",\"message\":\"" + esc(msg.toString()) + "\"}";
    }

    /** Minimal JSON string escaping (quotes, backslash, control characters). */
    private static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (ch < 0x20) {
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
            }
        }
        return sb.toString();
    }
}
