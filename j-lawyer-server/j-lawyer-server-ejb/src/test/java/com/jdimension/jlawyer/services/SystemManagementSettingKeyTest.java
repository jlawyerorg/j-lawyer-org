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

import com.jdimension.jlawyer.persistence.ServerSettingsBean;
import com.jdimension.jlawyer.persistence.ServerSettingsBeanFacadeLocal;
import com.jdimension.jlawyer.server.services.settings.ServerSettingsKeys;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.HashMap;
import java.util.Map;
import javax.ejb.EJBAccessException;
import javax.ejb.SessionContext;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Validation of setting keys.
 */
public class SystemManagementSettingKeyTest {

    private static final String PROTECTED = ServerSettingsKeys.SERVERCONF_SCANNER_OCRCMD;
    private static final String OPEN = "plugins.someform.somesetting";

    private final Map<String, ServerSettingsBean> rows = new HashMap<>();
    private SystemManagement service;

    @Before
    public void setUp() throws Exception {
        store(PROTECTED, "original");
        store(OPEN, "original");
        Principal principal = () -> "user";
        service = new SystemManagement();
        inject(service, "settingsFacade", Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ServerSettingsBeanFacadeLocal.class}, (p, m, args) -> {
            switch (m.getName()) {
                case "find":
                    return rows.get(((String) args[0]).replaceAll(" +$", ""));
                case "edit":
                    return null;
                default:
                    throw new UnsupportedOperationException(m.getName());
            }
        }));
        inject(service, "context", Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{SessionContext.class}, (p, m, args) -> {
            switch (m.getName()) {
                case "isCallerInRole":
                    return "loginRole".equals(args[0]);
                case "getCallerPrincipal":
                    return principal;
                default:
                    throw new UnsupportedOperationException(m.getName());
            }
        }));
    }

    @Test
    public void keysWithSurroundingWhitespaceAreRejected() {
        for (String key : new String[]{PROTECTED, PROTECTED + " ", PROTECTED + "  ", " " + PROTECTED, OPEN + " "}) {
            assertThrows(key, EJBAccessException.class, () -> service.getSetting(key));
            assertThrows(key, EJBAccessException.class, () -> service.hasSetting(key));
            assertThrows(key, EJBAccessException.class, () -> service.setSetting(key, "changed"));
        }
        assertEquals("original", rows.get(PROTECTED).getSettingValue());
        assertEquals("original", rows.get(OPEN).getSettingValue());
    }

    @Test
    public void wellFormedKeysStillWork() {
        assertTrue(service.hasSetting(OPEN));
        assertTrue(service.setSetting(OPEN, "changed"));
        assertEquals("changed", service.getSetting(OPEN).getSettingValue());
    }

    private void store(String key, String value) {
        ServerSettingsBean b = new ServerSettingsBean(key);
        b.setSettingValue(value);
        rows.put(key, b);
    }

    private static void inject(SystemManagement service, String name, Object value) throws Exception {
        Field f = SystemManagement.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(service, value);
    }
}
