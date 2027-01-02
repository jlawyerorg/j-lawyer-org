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

import com.jdimension.jlawyer.persistence.AddressBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileReviewsBean;
import com.jdimension.jlawyer.persistence.Invoice;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Hashtable;
import java.util.List;
import java.util.stream.Collectors;
import javax.naming.Context;
import javax.naming.spi.InitialContextFactory;
import javax.ws.rs.core.Response;
import org.jlawyer.io.rest.v8.pojo.RestfulCalendarEventV8;
import org.jlawyer.io.rest.v8.pojo.RestfulCaseOverviewV8;
import org.jlawyer.io.rest.v8.pojo.RestfulContactOverviewV8;
import org.jlawyer.io.rest.v8.pojo.RestfulInvoiceSearchHitV8;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/** Global search over cases, contacts, calendar entries and invoices. */
public class SearchEndpointV8Test {

    private static Object result;
    private static String requestedTerm;
    private String previousFactory;
    private final SearchEndpointV8 endpoint = new SearchEndpointV8();

    @Before
    public void setUp() {
        previousFactory = System.getProperty(Context.INITIAL_CONTEXT_FACTORY);
        System.setProperty(Context.INITIAL_CONTEXT_FACTORY, Services.class.getName());
        requestedTerm = null;
    }

    @After
    public void tearDown() {
        if (previousFactory == null) {
            System.clearProperty(Context.INITIAL_CONTEXT_FACTORY);
        } else {
            System.setProperty(Context.INITIAL_CONTEXT_FACTORY, previousFactory);
        }
    }

    @Test
    public void aSearchTermIsRequired() {
        Assert.assertEquals(400, endpoint.searchCases(null, null, 10).getStatus());
        Assert.assertEquals(400, endpoint.searchContacts(" ", 10).getStatus());
        Assert.assertEquals(400, endpoint.searchEvents("", 10).getStatus());
        Assert.assertEquals(400, endpoint.searchInvoices("", 10).getStatus());
        Assert.assertNull(requestedTerm);
    }

    @Test
    public void fulltextReturnsAsManyHitsAsTheDesktopClientRequests() {
        result = new ArrayList<>();
        Assert.assertEquals(200, endpoint.searchFulltext("dateiname:vertrag", 1000, null).getStatus());
        Assert.assertEquals("dateiname:vertrag", requestedTerm);
        Assert.assertEquals(200, endpoint.searchFulltext("x", 5000, null).getStatus());
        Assert.assertEquals(400, endpoint.searchFulltext("x", 5001, null).getStatus());
        Assert.assertEquals(400, endpoint.searchFulltext("x", 0, null).getStatus());
    }

    @Test
    public void casesAreFilteredBeforeTheLimitApplies() {
        result = new ArchiveFileBean[]{
            caseBean("old", 1000L, false), caseBean("undated", null, false),
            caseBean("archived", 3000L, true), caseBean("new", 2000L, false)};

        Assert.assertEquals(Arrays.asList("new", "old"), caseIds(endpoint.searchCases(" muster ", false, 2)));
        Assert.assertEquals("muster", requestedTerm);
        Assert.assertEquals(Collections.singletonList("archived"), caseIds(endpoint.searchCases("muster", true, 100)));
        Assert.assertEquals(Arrays.asList("archived", "new", "old", "undated"), caseIds(endpoint.searchCases("muster", null, 100)));
        // limits below 1 do not turn into an empty or failing request
        Assert.assertEquals(1, caseIds(endpoint.searchCases("muster", null, 0)).size());
    }

    @Test
    public void contactsAreSortedByDisplayName() {
        AddressBean b = new AddressBean("b");
        b.setName("berta");
        AddressBean a = new AddressBean("a");
        a.setName("Anton");
        result = new AddressBean[]{b, a};

        List<RestfulContactOverviewV8> rows = entity(endpoint.searchContacts("x", 10));
        Assert.assertEquals("a", rows.get(0).getId());
        Assert.assertEquals("b", rows.get(1).getId());
    }

    @Test
    public void eventsMatchByTextAndByCase() {
        ArchiveFileBean afb = caseBean("case1", 1L, false);
        afb.setFileNumberMain("00001/27");
        afb.setName("Mustermann ./. Muster");
        ArchiveFileBean other = caseBean("case2", 1L, false);
        other.setFileNumberMain("00002/27");
        other.setName("Andere");
        result = Arrays.asList(
                event("bySummary", "GÜTETERMIN", null, other, 1000L),
                event("byDescription", "x", "zum Gütetermin", other, 3000L),
                event("none", null, null, null, 2000L),
                event("byCase", "x", null, afb, 2000L));

        Assert.assertEquals(Arrays.asList("byDescription", "bySummary"), eventIds("gütetermin"));
        Assert.assertEquals(Collections.singletonList("byCase"), eventIds("mustermann"));
        Assert.assertEquals(Collections.singletonList("byCase"), eventIds("00001/27"));
    }

    @Test
    public void invoicesCarryTheirCaseAndOrphansAreSkipped() {
        Invoice inv = new Invoice();
        inv.setId("i1");
        inv.setInvoiceNumber("RE-1");
        inv.setStatus(Invoice.STATUS_OPEN);
        inv.setTotalGross(new BigDecimal("119.00"));
        inv.setArchiveFileKey(caseBean("case1", 1L, false));
        result = Arrays.asList(new Invoice(), inv);

        List<RestfulInvoiceSearchHitV8> rows = entity(endpoint.searchInvoices("re", 10));
        Assert.assertEquals(1, rows.size());
        Assert.assertEquals("RE-1", rows.get(0).getInvoiceNumber());
        Assert.assertEquals("offen", rows.get(0).getStatus());
        Assert.assertEquals("case1", rows.get(0).getCaseId());
        Assert.assertNull(rows.get(0).getType());
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> entity(Response response) {
        Assert.assertEquals(200, response.getStatus());
        return (List<T>) response.getEntity();
    }

    private static List<String> caseIds(Response response) {
        return SearchEndpointV8Test.<RestfulCaseOverviewV8>entity(response).stream()
                .map(RestfulCaseOverviewV8::getId).collect(Collectors.toList());
    }

    private List<String> eventIds(String term) {
        return SearchEndpointV8Test.<RestfulCalendarEventV8>entity(endpoint.searchEvents(term, 10)).stream()
                .map(RestfulCalendarEventV8::getId).collect(Collectors.toList());
    }

    private static ArchiveFileBean caseBean(String id, Long changed, boolean archived) {
        ArchiveFileBean afb = new ArchiveFileBean(id);
        afb.setDateChanged(changed == null ? null : new Date(changed));
        afb.setArchived(archived);
        return afb;
    }

    private static ArchiveFileReviewsBean event(String id, String summary, String description, ArchiveFileBean afb, long begin) {
        ArchiveFileReviewsBean rev = new ArchiveFileReviewsBean();
        rev.setId(id);
        rev.setSummary(summary);
        rev.setDescription(description);
        rev.setArchiveFileKey(afb);
        rev.setBeginDate(new Date(begin));
        return rev;
    }

    /** Hands out one stub for every service; its search methods return the prepared result. */
    public static class Services implements InitialContextFactory {

        @Override
        public Context getInitialContext(Hashtable<?, ?> environment) {
            return proxy(Context.class, (p, method, args) -> {
                String name = (String) args[0];
                return proxy(Class.forName(name.substring(name.indexOf('!') + 1)), (s, m, a) -> {
                    requestedTerm = a == null ? null : (String) a[0];
                    return result;
                });
            });
        }
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
