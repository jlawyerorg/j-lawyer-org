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
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.Principal;
import javax.ejb.SessionContext;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

/**
 * File names of uploaded scans.
 */
public class SystemManagementObservedFileTest {

    private static final byte[] CONTENT = "scan".getBytes(StandardCharsets.UTF_8);

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File scanDir;
    private SystemManagement service;

    @Before
    public void setUp() throws Exception {
        scanDir = tmp.newFolder("scans");
        ServerSettingsBean dir = new ServerSettingsBean();
        dir.setSettingValue(scanDir.getPath());
        Principal principal = () -> "user";
        service = new SystemManagement();
        inject(service, "settingsFacade", Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ServerSettingsBeanFacadeLocal.class}, (p, m, args) -> dir));
        inject(service, "context", Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{SessionContext.class}, (p, m, args) -> principal));
    }

    @Test
    public void namesWithPathElementsAreRejected() {
        for (String name : new String[]{"../scan.txt", "sub/scan.txt", "/scan.txt", "..\\scan.txt", "..", ""}) {
            assertThrows(name, Exception.class, () -> service.addObservedFile(name, CONTENT, "test"));
        }
        assertArrayEquals(new String[]{"scans"}, tmp.getRoot().list());
        assertEquals(0, scanDir.list().length);
    }

    @Test
    public void simpleNamesAreStored() throws Exception {
        service.addObservedFile("Scan Müller (1).txt", CONTENT, "test");
        service.addObservedFile("Scan Müller (1).txt", CONTENT, "test");
        assertArrayEquals(CONTENT, Files.readAllBytes(new File(scanDir, "Scan Müller (1).txt").toPath()));
        assertArrayEquals(CONTENT, Files.readAllBytes(new File(scanDir, "(2) Scan Müller (1).txt").toPath()));
    }

    private static void inject(SystemManagement service, String name, Object value) throws Exception {
        Field f = SystemManagement.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(service, value);
    }
}
