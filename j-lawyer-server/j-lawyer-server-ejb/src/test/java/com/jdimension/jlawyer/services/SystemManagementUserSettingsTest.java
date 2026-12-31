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
package com.jdimension.jlawyer.services;

import com.jdimension.jlawyer.persistence.AppRoleBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.AppUserBean;
import com.jdimension.jlawyer.persistence.AppUserBeanFacadeLocal;
import com.jdimension.jlawyer.server.services.settings.UserSettingsKeys;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import javax.ejb.EJBAccessException;
import javax.ejb.SessionContext;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Access to personal settings and avatars.
 */
public class SystemManagementUserSettingsTest {

    private static final byte[] SETTINGS = (UserSettingsKeys.USER_AVATAR + "=cat.png\nkey=value\n").getBytes(StandardCharsets.ISO_8859_1);

    private AppUserBean owner;
    private String caller;
    private List<String> callerRoles;
    private AppUserBean saved;
    private SystemManagement service;

    @Before
    public void setUp() throws Exception {
        owner = new AppUserBean("owner");
        owner.setSettings(SETTINGS);
        AppUserBean plain = new AppUserBean("plain");
        service = new SystemManagement();
        inject("context", fake(SessionContext.class, (m, a) -> "isCallerInRole".equals(m) ? (Object) callerRoles.contains((String) a[0]) : (Principal) () -> caller));
        inject("userBeanFacade", fake(AppUserBeanFacadeLocal.class, (m, a) -> {
            switch (m) {
                case "findAll":
                    return Arrays.asList(owner, plain);
                case "edit":
                    saved = (AppUserBean) a[0];
                    return null;
                default:
                    return "owner".equals(a[0]) ? owner : "plain".equals(a[0]) ? plain : null;
            }
        }));
        inject("roleBeanFacade", fake(AppRoleBeanFacadeLocal.class, (m, a) -> Collections.emptyList()));
        inject("edaIdAllocator", fake(EdaIdAllocatorLocal.class, (m, a) -> null));
    }

    @Test
    public void ownSettingsAreReadAndWritten() {
        // the database ignores trailing spaces in the login name
        for (String name : new String[]{"owner", "owner "}) {
            as(name, "loginRole");
            Properties p = service.getUserSettings(new AppUserBean("owner"));
            assertEquals("value", p.getProperty("key"));
            p.setProperty("key", "value");
            service.setUserSettings(new AppUserBean("owner"), p);
            assertSame(owner, saved);
            assertNotNull(service.getUser("owner").getSettings());
        }
    }

    @Test
    public void settingsOfOthersAreRefused() {
        for (String role : new String[]{"loginRole", "adminRole", "sysAdminRole"}) {
            as("other", role);
            assertThrows(role, EJBAccessException.class, () -> service.getUserSettings(new AppUserBean("owner")));
            assertThrows(role, EJBAccessException.class, () -> service.setUserSettings(new AppUserBean("owner"), new Properties()));
            assertThrows(role, EJBAccessException.class, () -> service.getUserSettings(null));
            assertNull(role, service.getUser("owner").getSettings());
            assertNull(role, service.getUsers().get(0).getSettings());
        }
        assertNull(saved);
        assertArrayEquals(SETTINGS, owner.getSettings());
    }

    @Test
    public void avatarIsAvailableForAllUsers() {
        as("other", "loginRole");
        assertEquals("cat.png", service.getUserAvatar("owner"));
        assertEquals("", service.getUserAvatar("plain"));
        assertNull(service.getUserAvatar("unknown"));
    }

    @Test
    public void updateUserKeepsStoredSettings() throws Exception {
        as("other", "adminRole");
        for (byte[] sent : new byte[][]{null, {1}}) {
            AppUserBean u = service.getUser("owner");
            assertNotSame(owner, u);
            u.setSettings(sent);
            AppUserBean result = service.updateUser(u, new ArrayList<>());
            assertArrayEquals(SETTINGS, saved.getSettings());
            assertNull(result.getSettings());
        }
    }

    private void as(String principal, String... roles) {
        this.caller = principal;
        this.callerRoles = Arrays.asList(roles);
    }

    private interface Answer {
        Object get(String method, Object[] args);
    }

    private static <T> T fake(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, args) -> answer.get(m.getName(), args)));
    }

    private void inject(String name, Object value) throws Exception {
        Field f = SystemManagement.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(service, value);
    }
}
