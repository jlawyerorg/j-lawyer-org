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
import com.jdimension.jlawyer.persistence.InstantMessage;
import com.jdimension.jlawyer.persistence.InstantMessageMention;
import com.jdimension.jlawyer.persistence.MailboxSetup;
import com.jdimension.jlawyer.server.constants.MonitoringConstants;
import com.jdimension.jlawyer.services.EmailServiceLocal;
import com.jdimension.jlawyer.services.MessagingServiceLocal;
import com.jdimension.jlawyer.services.SecurityServiceLocal;
import com.jdimension.jlawyer.services.SingletonServiceLocal;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.spi.InitialContextFactory;
import javax.ws.rs.core.SecurityContext;
import org.jlawyer.io.rest.v8.pojo.RestfulNotificationsV8;
import org.jlawyer.io.rest.v8.pojo.RestfulOpenMentionV8;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/** Indicator values of the web client: mail counts, open mentions and system status. */
public class NotificationsEndpointV8Test {

    private static int level;
    private static boolean mailFails;
    private static List<InstantMessageMention> mentions;
    private static List<?> requestedMailboxes;
    private String previousFactory;
    private NotificationsEndpointV8 endpoint;

    @Before
    public void setUp() {
        previousFactory = System.getProperty(Context.INITIAL_CONTEXT_FACTORY);
        System.setProperty(Context.INITIAL_CONTEXT_FACTORY, Services.class.getName());
        level = MonitoringConstants.LEVEL_NORMAL;
        mailFails = false;
        mentions = Collections.emptyList();
        requestedMailboxes = null;
        endpoint = new NotificationsEndpointV8();
        endpoint.securityContext = proxy(SecurityContext.class, (p, m, a) -> (Principal) () -> "erika");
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
    public void countsOnlyTheMailboxesOfTheCaller() {
        Assert.assertEquals(Collections.singletonMap("mb1", 4), get().getInboxUnread());
        Assert.assertEquals(Collections.singletonList("mb1"), requestedMailboxes);
    }

    @Test
    public void mentionsCarryMessageAndCase() {
        ArchiveFileBean afb = new ArchiveFileBean("case1");
        afb.setFileNumberMain("00001/27");
        afb.setName("Mustermann ./. Muster");
        mentions = Arrays.asList(mention("m1", afb), mention("m2", null));

        List<RestfulOpenMentionV8> result = get().getOpenMentions();

        Assert.assertEquals(2, result.size());
        Assert.assertEquals("m1", result.get(0).getId());
        Assert.assertEquals("max", result.get(0).getSender());
        Assert.assertEquals(Long.valueOf(1000L), result.get(0).getSent());
        Assert.assertEquals("case1", result.get(0).getCaseId());
        Assert.assertEquals("00001/27", result.get(0).getCaseFileNumber());
        Assert.assertNull(result.get(1).getCaseId());
    }

    @Test
    public void statusLevelsAreNamed() {
        Assert.assertEquals("normal", get().getSystemStatus());
        level = MonitoringConstants.LEVEL_WARNING;
        Assert.assertEquals("warning", get().getSystemStatus());
        level = MonitoringConstants.LEVEL_ERROR;
        Assert.assertEquals("error", get().getSystemStatus());
        // no monitoring run since the server started
        level = 0;
        Assert.assertEquals("normal", get().getSystemStatus());
    }

    @Test
    public void aFailingPartDoesNotHideTheOthers() {
        mailFails = true;
        level = MonitoringConstants.LEVEL_ERROR;
        mentions = Collections.singletonList(mention("m1", null));

        RestfulNotificationsV8 result = get();

        Assert.assertNull(result.getInboxUnread());
        Assert.assertEquals(1, result.getOpenMentions().size());
        Assert.assertEquals("error", result.getSystemStatus());
    }

    private RestfulNotificationsV8 get() {
        return (RestfulNotificationsV8) endpoint.getNotifications().getEntity();
    }

    private static InstantMessageMention mention(String id, ArchiveFileBean caseContext) {
        InstantMessage message = new InstantMessage();
        message.setId("msg-" + id);
        message.setSender("max");
        message.setContent("@erika bitte prüfen");
        message.setSent(new Date(1000L));
        message.setCaseContext(caseContext);
        InstantMessageMention m = new InstantMessageMention(id);
        m.setPrincipal("erika");
        m.setMessage(message);
        return m;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(NotificationsEndpointV8Test.class.getClassLoader(), new Class<?>[]{type}, handler));
    }

    /** Naming context with the four services the endpoint uses. */
    public static class Services implements InitialContextFactory {

        @Override
        public Context getInitialContext(Hashtable<?, ?> env) {
            return proxy(Context.class, (p, m, a) -> "lookup".equals(m.getName()) ? service(String.valueOf(a[0])) : null);
        }

        private static Object service(String name) throws NamingException {
            if (name.endsWith(".SecurityServiceLocal")) {
                return proxy(SecurityServiceLocal.class, (p, m, a) -> {
                    Assert.assertEquals("erika", a[0]);
                    MailboxSetup ms = new MailboxSetup();
                    ms.setId("mb1");
                    return Collections.singletonList(ms);
                });
            }
            if (name.endsWith(".EmailServiceLocal")) {
                return proxy(EmailServiceLocal.class, (p, m, a) -> {
                    if (mailFails) {
                        throw new Exception("mail");
                    }
                    requestedMailboxes = (List<?>) a[0];
                    Map<String, Integer> counts = Collections.singletonMap("mb1", 4);
                    return counts;
                });
            }
            if (name.endsWith(".MessagingServiceLocal")) {
                return proxy(MessagingServiceLocal.class, (p, m, a) -> mentions);
            }
            if (name.endsWith(".SingletonServiceLocal")) {
                return proxy(SingletonServiceLocal.class, (p, m, a) -> level);
            }
            throw new NamingException(name);
        }
    }
}
