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
import org.jlawyer.io.rest.tools.RestErrorResponses;

import com.jdimension.jlawyer.persistence.AddressBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileReviewsBean;
import com.jdimension.jlawyer.services.AddressServiceLocal;
import com.jdimension.jlawyer.services.ArchiveFileServiceLocal;
import com.jdimension.jlawyer.services.CalendarServiceLocal;
import com.jdimension.jlawyer.services.InvoiceServiceLocal;
import com.jdimension.jlawyer.services.SearchServiceLocal;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import io.swagger.annotations.ApiResponse;
import io.swagger.annotations.ApiResponses;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;
import java.util.stream.Collectors;
import javax.annotation.security.RolesAllowed;
import javax.ejb.Stateless;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.ws.rs.Consumes;
import javax.ws.rs.DefaultValue;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.jlawyer.io.rest.v8.pojo.RestfulCalendarEventV8;
import org.jlawyer.io.rest.v8.pojo.RestfulCaseOverviewV8;
import org.jlawyer.io.rest.v8.pojo.RestfulContactOverviewV8;
import org.jlawyer.io.rest.v8.pojo.RestfulInvoiceSearchHitV8;
import org.jlawyer.io.rest.v8.pojo.RestfulSearchHitV8;
import org.jlawyer.search.SearchException;
import org.jlawyer.search.SearchHit;

@Stateless
@Path("/v8/search")
@Consumes({"application/json"})
@Produces({"application/json"})
@Api(tags={"Search"})
public class SearchEndpointV8 implements SearchEndpointLocalV8 {

    private static final Logger log = Logger.getLogger(SearchEndpointV8.class.getName());
    private static final String LOOKUP_SEARCH = "java:global/j-lawyer-server/j-lawyer-server-ejb/SearchService!com.jdimension.jlawyer.services.SearchServiceLocal";
    private static final String LOOKUP_CASES = "java:global/j-lawyer-server/j-lawyer-server-ejb/ArchiveFileService!com.jdimension.jlawyer.services.ArchiveFileServiceLocal";
    private static final String LOOKUP_ADDRESSES = "java:global/j-lawyer-server/j-lawyer-server-ejb/AddressService!com.jdimension.jlawyer.services.AddressServiceLocal";
    private static final String LOOKUP_CALENDAR = "java:global/j-lawyer-server/j-lawyer-server-ejb/CalendarService!com.jdimension.jlawyer.services.CalendarServiceLocal";
    private static final String LOOKUP_INVOICES = "java:global/j-lawyer-server/j-lawyer-server-ejb/InvoiceService!com.jdimension.jlawyer.services.InvoiceServiceLocal";
    private static final int MAX_DOCS_LIMIT = 5000;
    private static final int MAX_RESULTS = 500;
    private static final Comparator<Date> NEWEST_FIRST = Comparator.nullsLast(Comparator.reverseOrder());

    /**
     * Searches the global fulltext document index. Optionally, the search can be restricted to
     * the documents of a single case: the restriction is applied within the index query, so
     * maxDocs applies to the hits of that case only. Without caseId, all cases the caller has
     * access to are searched.
     *
     * @param query search query
     * @param maxDocs maximum number of results (1 to 5000)
     * @param caseId optional: id of the case to restrict the search to
     * @response 400 Missing or invalid search parameters
     * @response 401 User not authorized
     * @response 403 User not authenticated or no access to the given case
     * @response 404 Case not found
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/fulltext")
    @RolesAllowed({"readArchiveFileRole"})
    @ApiOperation(value="Searches the global fulltext document index, optionally restricted to a single case", response=RestfulSearchHitV8.class, responseContainer="List")
    @ApiResponses({@ApiResponse(code=400, message="Bad Request"), @ApiResponse(code=403, message="User has no access to the case"), @ApiResponse(code=404, message="Case not found")})
    public Response searchFulltext(@QueryParam("query") String query, @QueryParam("maxDocs") @DefaultValue("50") int maxDocs,
            @ApiParam(value="optional: restrict the search to the documents of the case with this id", required=false) @QueryParam("caseId") String caseId) {
        if (query == null || query.trim().isEmpty()) {
            return badRequest("query parameter is required");
        }
        if (maxDocs < 1 || maxDocs > MAX_DOCS_LIMIT) {
            return badRequest("maxDocs must be between 1 and " + MAX_DOCS_LIMIT);
        }

        try {
            InitialContext ic = new InitialContext();
            SearchServiceLocal searchService = (SearchServiceLocal) ic.lookup(LOOKUP_SEARCH);
            ArrayList<SearchHit> hits;
            if (caseId != null && !caseId.trim().isEmpty()) {
                String id = caseId.trim();
                // getArchiveFile enforces the caller's access to the case (checkGroupsForCase);
                // a denied access is mapped to 403 by RestErrorResponses in the catch block below
                ArchiveFileServiceLocal cases = (ArchiveFileServiceLocal) ic.lookup(LOOKUP_CASES);
                if (cases.getArchiveFile(id) == null) {
                    log.warn("case with id " + id + " does not exist");
                    return Response.status(Response.Status.NOT_FOUND).build();
                }
                hits = searchService.search(query.trim(), maxDocs, id);
            } else {
                hits = searchService.search(query.trim(), maxDocs);
            }
            ArrayList<RestfulSearchHitV8> result = new ArrayList<>();
            if (hits != null) {
                for (SearchHit hit : hits) {
                    result.add(RestfulSearchHitV8.fromSearchHit(hit));
                }
            }
            return Response.ok(result).build();
        } catch (NamingException ex) {
            log.error("can not lookup search service", ex);
            return RestErrorResponses.serverError(ex);
        } catch (SearchException ex) {
            log.error("can not search fulltext index", ex);
            return RestErrorResponses.serverError(ex);
        } catch (Exception ex) {
            log.error("unexpected error while searching fulltext index", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Searches the cases the caller has access to, most recently changed first. Covers the same
     * fields as the global search of the desktop client (among others file number, name, reason,
     * custom fields and the references of the parties).
     *
     * @param query search term
     * @param archived optional: true for archived cases only, false for active cases only
     * @param limit maximum number of results (1 to 500)
     * @response 400 Missing search term
     * @response 401 User not authorized
     * @response 403 User not authenticated
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/cases")
    @RolesAllowed({"readArchiveFileRole"})
    @ApiOperation(value="Searches cases like the global search of the desktop client", response=RestfulCaseOverviewV8.class, responseContainer="List")
    @ApiResponses({@ApiResponse(code=400, message="Bad Request")})
    public Response searchCases(@QueryParam("query") String query, @QueryParam("archived") Boolean archived, @QueryParam("limit") @DefaultValue("100") int limit) {
        if (query == null || query.trim().isEmpty()) {
            return badRequest("query is required");
        }
        try {
            ArchiveFileServiceLocal cases = (ArchiveFileServiceLocal) new InitialContext().lookup(LOOKUP_CASES);
            return Response.ok(Arrays.stream(cases.searchSimple(query.trim()))
                    .filter(c -> archived == null || archived == c.isArchived())
                    .sorted(Comparator.comparing(ArchiveFileBean::getDateChanged, NEWEST_FIRST))
                    .limit(cap(limit))
                    .map(RestfulCaseOverviewV8::fromArchiveFile)
                    .collect(Collectors.toList())).build();
        } catch (Exception ex) {
            log.error("can not search cases", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Searches contacts, sorted by display name. Covers the same fields as the global search of the
     * desktop client (among others names, e-mail addresses, phone numbers and custom fields).
     *
     * @param query search term
     * @param limit maximum number of results (1 to 500)
     * @response 400 Missing search term
     * @response 401 User not authorized
     * @response 403 User not authenticated
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/contacts")
    @RolesAllowed({"readAddressRole"})
    @ApiOperation(value="Searches contacts like the global search of the desktop client", response=RestfulContactOverviewV8.class, responseContainer="List")
    @ApiResponses({@ApiResponse(code=400, message="Bad Request")})
    public Response searchContacts(@QueryParam("query") String query, @QueryParam("limit") @DefaultValue("100") int limit) {
        if (query == null || query.trim().isEmpty()) {
            return badRequest("query is required");
        }
        try {
            AddressServiceLocal addresses = (AddressServiceLocal) new InitialContext().lookup(LOOKUP_ADDRESSES);
            return Response.ok(Arrays.stream(addresses.searchSimple(query.trim()))
                    .sorted(Comparator.comparing(AddressBean::toDisplayName, String.CASE_INSENSITIVE_ORDER))
                    .limit(cap(limit))
                    .map(RestfulContactOverviewV8::fromAddressBean)
                    .collect(Collectors.toList())).build();
        } catch (Exception ex) {
            log.error("can not search contacts", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Searches the open calendar entries of the cases the caller has access to, latest first. An
     * entry matches by summary, description, or file number or name of its case. Linked documents
     * are not part of the result.
     *
     * @param query search term
     * @param limit maximum number of results (1 to 500)
     * @response 400 Missing search term
     * @response 401 User not authorized
     * @response 403 User not authenticated
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/events")
    @RolesAllowed({"readArchiveFileRole"})
    @ApiOperation(value="Searches open calendar entries", response=RestfulCalendarEventV8.class, responseContainer="List")
    @ApiResponses({@ApiResponse(code=400, message="Bad Request")})
    public Response searchEvents(@QueryParam("query") String query, @QueryParam("limit") @DefaultValue("100") int limit) {
        if (query == null || query.trim().isEmpty()) {
            return badRequest("query is required");
        }
        try {
            CalendarServiceLocal calendar = (CalendarServiceLocal) new InitialContext().lookup(LOOKUP_CALENDAR);
            String term = query.trim().toLowerCase(Locale.GERMAN);
            return Response.ok(calendar.getAllOpenReviews().stream()
                    .filter(r -> matches(r, term))
                    .sorted(Comparator.comparing(ArchiveFileReviewsBean::getBeginDate, NEWEST_FIRST))
                    .limit(cap(limit))
                    .map(RestfulCalendarEventV8::fromReview)
                    .collect(Collectors.toList())).build();
        } catch (Exception ex) {
            log.error("can not search events", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Searches invoices by number or name in the cases the caller has access to, newest first. The
     * service returns at most 100 invoices.
     *
     * @param query search term
     * @param limit maximum number of results (1 to 500)
     * @response 400 Missing search term
     * @response 401 User not authorized
     * @response 403 User not authenticated
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/invoices")
    @RolesAllowed({"readArchiveFileRole"})
    @ApiOperation(value="Searches invoices by number or name", response=RestfulInvoiceSearchHitV8.class, responseContainer="List")
    @ApiResponses({@ApiResponse(code=400, message="Bad Request")})
    public Response searchInvoices(@QueryParam("query") String query, @QueryParam("limit") @DefaultValue("100") int limit) {
        if (query == null || query.trim().isEmpty()) {
            return badRequest("query is required");
        }
        try {
            InvoiceServiceLocal invoices = (InvoiceServiceLocal) new InitialContext().lookup(LOOKUP_INVOICES);
            return Response.ok(invoices.searchInvoices(query.trim()).stream()
                    .filter(i -> i.getArchiveFileKey() != null)
                    .limit(cap(limit))
                    .map(RestfulInvoiceSearchHitV8::fromInvoice)
                    .collect(Collectors.toList())).build();
        } catch (Exception ex) {
            log.error("can not search invoices", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Triggers a full re-index of the global fulltext document index. The rebuild runs
     * asynchronously; this operation returns immediately once the request has been
     * queued. System administrator role required.
     *
     * @response 202 Re-index has been started
     * @response 401 User not authorized
     * @response 403 User not authenticated
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/reindex")
    @RolesAllowed({"sysAdminRole"})
    @ApiOperation(value="Triggers a full, asynchronous re-index of the global fulltext document index")
    public Response reIndexAll() {
        try {
            InitialContext ic = new InitialContext();
            SearchServiceLocal searchService = (SearchServiceLocal) ic.lookup(LOOKUP_SEARCH);
            searchService.reIndexAll();
            return Response.status(Response.Status.ACCEPTED).build();
        } catch (NamingException ex) {
            log.error("can not lookup search service", ex);
            return RestErrorResponses.serverError(ex);
        } catch (Exception ex) {
            log.error("unexpected error while triggering fulltext re-index", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    private static int cap(int limit) {
        return Math.max(1, Math.min(limit, MAX_RESULTS));
    }

    private static boolean matches(ArchiveFileReviewsBean review, String term) {
        ArchiveFileBean afb = review.getArchiveFileKey();
        return contains(review.getSummary(), term) || contains(review.getDescription(), term)
                || (afb != null && (contains(afb.getName(), term) || contains(afb.getFileNumber(), term)));
    }

    private static boolean contains(String value, String term) {
        return value != null && value.toLowerCase(Locale.GERMAN).contains(term);
    }

    private Response badRequest(String message) {
        return Response.status(Response.Status.BAD_REQUEST)
                .entity("{\"error\":\"" + message + "\"}")
                .build();
    }

}
