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

import com.jdimension.jlawyer.persistence.AppRoleBean;
import com.jdimension.jlawyer.persistence.AppRoleBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.AppUserBean;
import com.jdimension.jlawyer.persistence.AppUserBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.CaseSyncSettings;
import com.jdimension.jlawyer.persistence.CaseSyncSettingsFacadeLocal;
import com.jdimension.jlawyer.security.Crypto;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import javax.ejb.SessionContext;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * beA certificate and certificate password in user data.
 */
public class UserBeaCredentialsTest {

    private static final byte[] CERT = {1, 2, 3};
    private static final String PWD = "encrypted";

    private AppUserBean owner;
    private String caller;
    private List<String> callerRoles;
    private AppUserBean saved;
    private CaseSyncSettings sync;
    private SystemManagement system;
    private final Map<String, Callable<AppUserBean>> reads = new LinkedHashMap<>();

    @Before
    public void setUp() throws Exception {
        owner = new AppUserBean("owner");
        owner.setDisplayName("Owner");
        owner.setPassword("hash");
        owner.setBeaCertificate(CERT);
        owner.setBeaCertificatePassword(PWD);
        ArchiveFileBean caseBean = new ArchiveFileBean("case");
        sync = new CaseSyncSettings("sync");
        sync.setArchiveFileKey(caseBean);
        sync.setUser(owner);

        SessionContext context = fake(SessionContext.class, (m, a) -> {
            if ("isCallerInRole".equals(m)) {
                return callerRoles.contains((String) a[0]);
            }
            return (Principal) () -> caller;
        });
        AppUserBeanFacadeLocal users = fake(AppUserBeanFacadeLocal.class, (m, a) -> {
            switch (m) {
                case "findAll":
                    return new ArrayList<>(Collections.singletonList(owner));
                case "edit":
                    saved = (AppUserBean) a[0];
                    return null;
                default:
                    return owner;
            }
        });
        AppRoleBean login = new AppRoleBean();
        login.setRole("loginRole");
        AppRoleBeanFacadeLocal roles = fake(AppRoleBeanFacadeLocal.class, (m, a) -> m.startsWith("find") ? Collections.singletonList(login) : null);

        system = new SystemManagement();
        inject(system, "context", context);
        inject(system, "userBeanFacade", users);
        inject(system, "roleBeanFacade", roles);
        inject(system, "edaIdAllocator", fake(EdaIdAllocatorLocal.class, (m, a) -> null));
        SecurityService security = new SecurityService();
        inject(security, "sessionContext", context);
        inject(security, "userBeanFacade", users);
        inject(security, "roleBeanFacade", roles);
        ArchiveFileService cases = new ArchiveFileService();
        inject(cases, "context", context);
        inject(cases, "userFacade", users);
        inject(cases, "archiveFileFacade", fake(ArchiveFileBeanFacadeLocal.class, (m, a) -> caseBean));
        inject(cases, "caseSyncFacade", fake(CaseSyncSettingsFacadeLocal.class, (m, a) -> Collections.singletonList(sync)));

        reads.put("getUser", () -> system.getUser("owner"));
        reads.put("getUsers", () -> system.getUsers().get(0));
        reads.put("getUsersHavingRole", () -> security.getUsersHavingRole("loginRole").get(0));
        reads.put("getMessagingEnabledUsers", () -> security.getMessagingEnabledUsers().get(0));
        reads.put("getCaseSyncs", () -> cases.getCaseSyncs("case").get(0).getUser());
        reads.put("getCaseSyncsForUser", () -> cases.getCaseSyncsForUser("owner").get(0).getUser());
    }

    @Test
    public void ownerAndAdministratorsGetCredentials() throws Exception {
        for (String[] c : new String[][]{{"owner", "loginRole"}, {"admin", "adminRole"}, {"sysadmin", "sysAdminRole"}}) {
            as(c[0], c[1]);
            for (Map.Entry<String, Callable<AppUserBean>> r : reads.entrySet()) {
                AppUserBean u = r.getValue().call();
                assertArrayEquals(r.getKey(), CERT, u.getBeaCertificate());
                assertEquals(r.getKey(), PWD, u.getBeaCertificatePassword());
                assertFalse(r.getKey(), u.isBeaCredentialsWithheld());
            }
        }
    }

    @Test
    public void otherUsersGetCopyWithoutCredentials() throws Exception {
        as("other", "loginRole");
        for (Map.Entry<String, Callable<AppUserBean>> r : reads.entrySet()) {
            AppUserBean u = r.getValue().call();
            assertNull(r.getKey(), u.getBeaCertificate());
            assertNull(r.getKey(), u.getBeaCertificatePassword());
            assertTrue(r.getKey(), u.isBeaCredentialsWithheld());
            assertTrue(r.getKey(), u.hasBeaCertificate());
            assertEquals(r.getKey(), "Owner", u.getDisplayName());
            // the entities themselves stay untouched
            assertArrayEquals(r.getKey(), CERT, owner.getBeaCertificate());
            assertEquals(r.getKey(), PWD, owner.getBeaCertificatePassword());
            assertSame(r.getKey(), owner, sync.getUser());
        }
    }

    @Test
    public void copyKeepsAllOtherFieldsAndMarkerIsSerialized() throws Exception {
        List<String> changed = Arrays.asList("beaCertificate", "beaCertificatePassword", "beaCredentialsWithheld", "withheldBeaCertificatePresent");
        AppUserBean copy = owner.copyWithoutBeaCredentials();
        for (Field f : AppUserBean.class.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) && !changed.contains(f.getName())) {
                f.setAccessible(true);
                assertEquals(f.getName(), f.get(owner), f.get(copy));
            }
        }
        AppUserBean received = transfer(copy);
        assertTrue(received.isBeaCredentialsWithheld());
        assertTrue(received.hasBeaCertificate());
        assertTrue(new AppUserBean("x").copyWithoutBeaCredentials().isBeaCredentialsWithheld());
        assertFalse(new AppUserBean("x").copyWithoutBeaCredentials().hasBeaCertificate());
    }

    @Test
    public void savingWithheldCopyKeepsStoredCredentials() throws Exception {
        for (String pwd : new String[]{null, Crypto.encrypt("")}) {
            AppUserBean u = loadAsOther();
            u.setBeaCertificate(null);
            u.setBeaCertificatePassword(pwd);
            u.setDisplayName("Changed");
            AppUserBean result = saveAsAdmin(u);
            assertArrayEquals(CERT, saved.getBeaCertificate());
            assertEquals(PWD, saved.getBeaCertificatePassword());
            assertEquals("Changed", saved.getDisplayName());
            assertFalse(result.isBeaCredentialsWithheld());
        }
    }

    @Test
    public void newCertificateIsSavedOnWithheldCopy() throws Exception {
        AppUserBean u = loadAsOther();
        u.setBeaCertificate(new byte[]{9});
        u.setBeaCertificatePassword("new");
        saveAsAdmin(u);
        assertArrayEquals(new byte[]{9}, saved.getBeaCertificate());
        assertEquals("new", saved.getBeaCertificatePassword());
    }

    @Test
    public void administratorCanRemoveCertificate() throws Exception {
        as("admin", "adminRole");
        AppUserBean u = transfer(system.getUser("owner"));
        u.setBeaCertificate(null);
        u.setBeaCertificatePassword(null);
        saveAsAdmin(u);
        assertNull(saved.getBeaCertificate());
        assertNull(saved.getBeaCertificatePassword());
    }

    private AppUserBean loadAsOther() throws Exception {
        as("other", "loginRole");
        return transfer(system.getUser("owner"));
    }

    private AppUserBean saveAsAdmin(AppUserBean u) throws Exception {
        as("other", "adminRole");
        // no login role in the list, the user limit is not part of this test
        return system.updateUser(transfer(u), new ArrayList<>());
    }

    private void as(String principal, String... roles) {
        this.caller = principal;
        this.callerRoles = Arrays.asList(roles);
    }

    /** what a client and the server exchange */
    private static AppUserBean transfer(AppUserBean u) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(u);
        }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            return (AppUserBean) in.readObject();
        }
    }

    private interface Answer {
        Object get(String method, Object[] args) throws Exception;
    }

    private static <T> T fake(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, args) -> answer.get(m.getName(), args)));
    }

    private static void inject(Object service, String name, Object value) throws Exception {
        Field f = service.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(service, value);
    }
}
