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

import com.jdimension.jlawyer.persistence.InstantMessage;
import com.jdimension.jlawyer.persistence.InstantMessageFacadeLocal;
import com.jdimension.jlawyer.persistence.InstantMessageMention;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;
import javax.ejb.SessionContext;
import org.junit.Assert;
import org.junit.Test;

/** Messages the caller sent and others have not completed yet. */
public class SentMentionsTest {

    @Test
    public void messagesTheCallerStillHasToCompleteAreLeftOut() throws Exception {
        Date since = new Date(1000L);
        MessagingService service = new MessagingService();
        set(service, "context", proxy(SessionContext.class, (p, m, a) -> (Principal) () -> "erika"));
        set(service, "messageFacade", proxy(InstantMessageFacadeLocal.class, (p, m, a) -> {
            Assert.assertEquals("findSentWithOpenMentions", m.getName());
            Assert.assertEquals(Arrays.asList("erika", since), Arrays.asList(a));
            return Arrays.asList(
                    message("others", mention("max", false)),
                    message("self", mention("max", false), mention("erika", false)),
                    message("selfDone", mention("max", false), mention("erika", true)));
        }));

        List<String> ids = service.getSentMessagesWithOpenMentions(since).stream().map(InstantMessage::getId).collect(Collectors.toList());

        Assert.assertEquals(Arrays.asList("others", "selfDone"), ids);
    }

    private static InstantMessage message(String id, InstantMessageMention... mentions) {
        InstantMessage m = new InstantMessage();
        m.setId(id);
        m.setMentions(Arrays.asList(mentions));
        return m;
    }

    private static InstantMessageMention mention(String principal, boolean done) {
        InstantMessageMention m = new InstantMessageMention("mention-" + principal);
        m.setPrincipal(principal);
        m.setDone(done);
        return m;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field f = MessagingService.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(SentMentionsTest.class.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
