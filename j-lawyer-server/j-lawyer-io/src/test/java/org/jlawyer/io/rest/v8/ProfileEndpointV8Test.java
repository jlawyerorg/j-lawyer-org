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

import com.jdimension.jlawyer.persistence.AppUserBean;
import com.jdimension.jlawyer.server.services.settings.UserSettingsKeys;
import com.jdimension.jlawyer.services.SystemManagementLocal;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.Hashtable;
import java.util.Properties;
import javax.naming.Context;
import javax.naming.spi.InitialContextFactory;
import javax.ws.rs.core.SecurityContext;
import org.jlawyer.io.rest.v8.pojo.RestfulCaseSearchSettingsV8;
import org.jlawyer.io.rest.v8.pojo.RestfulProfileSettingsV8;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/** Per-user settings the web client shares with the desktop client. */
public class ProfileEndpointV8Test {

    private static Properties stored;
    private String previousFactory;
    private ProfileEndpointV8 endpoint;

    @Before
    public void setUp() throws Exception {
        previousFactory = System.getProperty(Context.INITIAL_CONTEXT_FACTORY);
        System.setProperty(Context.INITIAL_CONTEXT_FACTORY, Services.class.getName());
        stored = new Properties();
        endpoint = new ProfileEndpointV8();
        Field f = ProfileEndpointV8.class.getDeclaredField("securityContext");
        f.setAccessible(true);
        f.set(endpoint, proxy(SecurityContext.class, (p, m, a) -> (Principal) () -> "erika"));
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
    public void fulltextSearchInCasesIsOffByDefaultAndKeepsOtherSettings() {
        stored.setProperty("other", "x");
        Assert.assertFalse(fulltext());

        Assert.assertEquals(200, endpoint.updateCaseSearchSettings(new RestfulCaseSearchSettingsV8(true)).getStatus());

        Assert.assertTrue(fulltext());
        Assert.assertEquals("true", stored.getProperty(UserSettingsKeys.CONF_CASES_SEARCH_FULLTEXT_INCASE));
        Assert.assertEquals("x", stored.getProperty("other"));
        Assert.assertEquals(400, endpoint.updateCaseSearchSettings(null).getStatus());
    }

    @Test
    public void timesheetDefaultsAreStoredInTheFormatOfTheDesktopClient() {
        RestfulProfileSettingsV8 s = new RestfulProfileSettingsV8();
        s.setDefaultTimesheetTemplateId("tpl1");
        s.setDefaultTimesheetInterval(6);
        s.setDefaultTimesheetActivity(" Telefonat ");
        Assert.assertEquals(200, endpoint.updateSettings(s).getStatus());
        Assert.assertEquals("tpl1", stored.getProperty(UserSettingsKeys.CONF_TIMESHEET_DEFAULT_TEMPLATE));
        Assert.assertEquals("6", stored.getProperty(UserSettingsKeys.CONF_TIMESHEET_DEFAULT_INTERVAL));
        Assert.assertEquals("Telefonat", stored.getProperty(UserSettingsKeys.CONF_TIMESHEET_DEFAULT_ACTIVITY));

        // a client that does not know the fields keeps the values
        Assert.assertEquals(200, endpoint.updateSettings(new RestfulProfileSettingsV8()).getStatus());
        Assert.assertEquals("6", stored.getProperty(UserSettingsKeys.CONF_TIMESHEET_DEFAULT_INTERVAL));
        Assert.assertEquals("tpl1", stored.getProperty(UserSettingsKeys.CONF_TIMESHEET_DEFAULT_TEMPLATE));

        s.setDefaultTimesheetInterval(0);
        Assert.assertEquals(200, endpoint.updateSettings(s).getStatus());
        Assert.assertEquals("", stored.getProperty(UserSettingsKeys.CONF_TIMESHEET_DEFAULT_INTERVAL));

        s.setDefaultTimesheetInterval(-1);
        Assert.assertEquals(400, endpoint.updateSettings(s).getStatus());
    }

    private boolean fulltext() {
        return ((RestfulCaseSearchSettingsV8) endpoint.getCaseSearchSettings().getEntity()).isFulltext();
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(ProfileEndpointV8Test.class.getClassLoader(), new Class<?>[]{type}, handler));
    }

    /** Naming context with the system management service only. */
    public static class Services implements InitialContextFactory {

        @Override
        public Context getInitialContext(Hashtable<?, ?> env) {
            return proxy(Context.class, (p, method, args) -> proxy(SystemManagementLocal.class, (s, m, a) -> {
                switch (m.getName()) {
                    case "getUser":
                        return new AppUserBean();
                    case "getUserSettings":
                        Properties copy = new Properties();
                        copy.putAll(stored);
                        return copy;
                    case "setUserSettings":
                        stored = (Properties) a[1];
                        return null;
                    default:
                        throw new UnsupportedOperationException(m.getName());
                }
            }));
        }
    }
}
