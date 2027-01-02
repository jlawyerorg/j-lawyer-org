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

import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileReviewsBean;
import com.jdimension.jlawyer.persistence.ArchiveFileTagsBean;
import com.jdimension.jlawyer.persistence.InstantMessage;
import com.jdimension.jlawyer.persistence.InstantMessageMention;
import com.jdimension.jlawyer.persistence.Invoice;
import com.jdimension.jlawyer.persistence.InvoiceStatusSummary;
import com.jdimension.jlawyer.services.ArchiveFileServiceLocal;
import com.jdimension.jlawyer.services.CalendarServiceLocal;
import com.jdimension.jlawyer.services.InvoiceServiceLocal;
import com.jdimension.jlawyer.services.MessagingServiceLocal;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.spi.InitialContextFactory;
import org.jlawyer.io.rest.v8.pojo.RestfulCalendarEventV8;
import org.jlawyer.io.rest.v8.pojo.RestfulOutstandingInvoicesV8;
import org.jlawyer.io.rest.v8.pojo.RestfulSentMentionsV8;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/** What the dashboard of the web client ("Mein Desktop") requests from the server. */
public class DashboardEndpointsV8Test {

    private static final List<String> calls = new ArrayList<>();
    private static Date since;
    private String previousFactory;

    @Before
    public void setUp() {
        previousFactory = System.getProperty(Context.INITIAL_CONTEXT_FACTORY);
        System.setProperty(Context.INITIAL_CONTEXT_FACTORY, Services.class.getName());
        calls.clear();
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
    public void usersRestrictPageAndTotal() {
        Assert.assertEquals(200, new CasesEndpointV8().listPage(0, 8, "open", null, Arrays.asList("erika", "max")).getStatus());
        Assert.assertEquals(Arrays.asList("countManagedCases[null, false, [erika, max]]", "getManagedCasesPage[null, false, [erika, max], 0, 8]"), calls);
    }

    @Test
    public void onlyOpenInvoicesBeforeTheirDueDateAreNotDue() {
        RestfulOutstandingInvoicesV8 r = (RestfulOutstandingInvoicesV8) new CasesEndpointV8().getOutstandingInvoices().getEntity();
        Assert.assertEquals(2, r.getNotDueCount());
        Assert.assertEquals(new BigDecimal("150.50"), r.getNotDueTotal());
        Assert.assertEquals(4, r.getDueCount());
        Assert.assertEquals(new BigDecimal("90.00"), r.getDueTotal());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void sentMessagesNameOnlyUsersWithOpenMentions() {
        List<RestfulSentMentionsV8> r = (List<RestfulSentMentionsV8>) new NotificationsEndpointV8().getSentMentions(30).getEntity();
        Assert.assertEquals(1, r.size());
        Assert.assertEquals(Collections.singletonList("anna"), r.get(0).getOpenFor());
        Assert.assertEquals("case1", r.get(0).getCaseId());
        Assert.assertEquals(30 * 86_400_000L, System.currentTimeMillis() - since.getTime(), 60_000d);
    }

    @Test
    public void caseDetailsAreOnlyLoadedOnRequest() {
        RestfulCalendarEventV8 plain = event(false);
        Assert.assertNull(plain.getCaseTags());
        Assert.assertNull(plain.getCaseReason());
        Assert.assertFalse(calls.toString(), calls.toString().contains("getTags"));

        RestfulCalendarEventV8 detailed = event(true);
        Assert.assertEquals("Kaufvertrag", detailed.getCaseReason());
        Assert.assertEquals(Arrays.asList("Gericht: AG Köln", "wichtig"), detailed.getCaseTags());
    }

    private static RestfulCalendarEventV8 event(boolean details) {
        List<?> events = (List<?>) new CalendarEndpointV8().listEvents(null, null, "all", "open", 10, details).getEntity();
        return (RestfulCalendarEventV8) events.get(0);
    }

    private static ArchiveFileBean caseBean() {
        ArchiveFileBean afb = new ArchiveFileBean("case1");
        afb.setFileNumberMain("00001/27");
        afb.setName("Mustermann ./. Muster");
        afb.setReason("Kaufvertrag");
        return afb;
    }

    private static InstantMessageMention mention(String principal, boolean done) {
        InstantMessageMention m = new InstantMessageMention("mention-" + principal);
        m.setPrincipal(principal);
        m.setDone(done);
        return m;
    }

    private static ArchiveFileTagsBean tag(String name, String value) {
        ArchiveFileTagsBean t = new ArchiveFileTagsBean();
        t.setTagName(name);
        t.setTagValue(value);
        return t;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(DashboardEndpointsV8Test.class.getClassLoader(), new Class<?>[]{type}, handler));
    }

    /** Naming context with the services the endpoints use. */
    public static class Services implements InitialContextFactory {

        @Override
        public Context getInitialContext(Hashtable<?, ?> env) {
            return proxy(Context.class, (p, m, a) -> "lookup".equals(m.getName()) ? service(String.valueOf(a[0])) : null);
        }

        private static Object service(String name) throws NamingException {
            if (name.endsWith(".ArchiveFileServiceLocal")) {
                return proxy(ArchiveFileServiceLocal.class, (p, m, a) -> {
                    calls.add(m.getName() + Arrays.toString(a));
                    if ("countManagedCases".equals(m.getName())) {
                        return 1L;
                    }
                    if ("getTags".equals(m.getName())) {
                        HashMap<String, ArrayList<ArchiveFileTagsBean>> tags = new HashMap<>();
                        tags.put("case1", new ArrayList<>(Arrays.asList(tag("wichtig", null), tag("Gericht", "AG Köln"))));
                        return tags;
                    }
                    return new ArrayList<>();
                });
            }
            if (name.endsWith(".InvoiceServiceLocal")) {
                return proxy(InvoiceServiceLocal.class, (p, m, a) -> Arrays.asList(
                        new InvoiceStatusSummary(Invoice.STATUS_OPEN, 2, new BigDecimal("500"), new BigDecimal("150.50")),
                        new InvoiceStatusSummary(-Invoice.STATUS_OPEN, 1, new BigDecimal("100"), new BigDecimal("50.00")),
                        new InvoiceStatusSummary(Invoice.STATUS_OPEN_REMINDER1, 3, new BigDecimal("60"), new BigDecimal("40.00"))));
            }
            if (name.endsWith(".MessagingServiceLocal")) {
                return proxy(MessagingServiceLocal.class, (p, m, a) -> {
                    since = (Date) a[0];
                    InstantMessage message = new InstantMessage();
                    message.setId("msg1");
                    message.setContent("@max @anna bitte prüfen");
                    message.setCaseContext(caseBean());
                    message.setMentions(Arrays.asList(mention("max", true), mention("anna", false)));
                    return Collections.singletonList(message);
                });
            }
            if (name.endsWith(".CalendarServiceLocal")) {
                return proxy(CalendarServiceLocal.class, (p, m, a) -> {
                    if ("getDocumentLinks".equals(m.getName())) {
                        return new HashMap<>();
                    }
                    ArchiveFileReviewsBean rev = new ArchiveFileReviewsBean();
                    rev.setId("e1");
                    rev.setArchiveFileKey(caseBean());
                    return Collections.singletonList(rev);
                });
            }
            throw new NamingException(name);
        }
    }
}
