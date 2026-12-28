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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.security.RolesAllowed;
import javax.ejb.Stateless;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.jlawyer.io.rest.tools.RestErrorResponses;
import org.jlawyer.io.rest.v6.TemplatesEndpointV6;
import org.jlawyer.io.rest.v6.pojo.RestfulPlaceholderV6;

/**
 * Document template endpoints added in v8. Complements {@code /v6/templates}.
 */
@Stateless
@Path("/v8/templates")
@Consumes({"application/json"})
@Produces({"application/json"})
@io.swagger.annotations.Api(tags = {"Templates"})
public class TemplatesEndpointV8 implements TemplatesEndpointLocalV8 {

    private static final Logger log = Logger.getLogger(TemplatesEndpointV8.class.getName());

    /**
     * Returns the placeholders of a document template together with the values they resolve to
     * for the given case - the same values PUT
     * /v6/templates/documents/{folder}/{template}/{caseId}/{fileName} fills in when no override is
     * given. Lets a client show the values before creating the document (desktop:
     * AddDocumentFromTemplateDialog). Script placeholders ("[[...]]") are excluded; keys carry
     * the surrounding curly braces and are sorted case-insensitively. Values that are not plain
     * text (e.g. tables) are returned as an empty string.
     *
     * @param folder the template folder hierarchy starting with / (URL-encoded as one segment)
     * @param template the file name of the template
     * @param caseId the id of the case
     * @return list of placeholder key/value pairs
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 There is no case with the given id
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/documents/{folder}/{template}/{caseId}/values")
    @RolesAllowed({"loginRole"})
    @io.swagger.annotations.ApiOperation(value = "Returns the placeholders of a document template with the values they resolve to for the given case.", response = RestfulPlaceholderV6.class, responseContainer = "List")
    public Response getPlaceHolderValuesForTemplate(@PathParam("folder") String folder, @PathParam("template") String template, @PathParam("caseId") String caseId) {
        try {
            HashMap<String, Object> values = TemplatesEndpointV6.resolvePlaceHolderValues(folder, template, caseId);
            if (values == null) {
                return RestErrorResponses.notFound("Akte mit ID " + caseId + " existiert nicht");
            }
            List<RestfulPlaceholderV6> result = new ArrayList<>();
            for (Map.Entry<String, Object> e : values.entrySet()) {
                RestfulPlaceholderV6 ph = new RestfulPlaceholderV6();
                ph.setPlaceHolderKey(e.getKey());
                ph.setPlaceHolderValue(e.getValue() instanceof String ? (String) e.getValue() : "");
                result.add(ph);
            }
            result.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.getPlaceHolderKey(), b.getPlaceHolderKey()));
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("can not resolve placeholder values for template " + template + " in folder " + folder + " using case " + caseId, ex);
            return RestErrorResponses.serverError(ex);
        }
    }
}
