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

import com.jdimension.jlawyer.persistence.AppOptionGroupBean;
import com.jdimension.jlawyer.persistence.AppOptionGroupBeanFacadeLocal;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.ejb.EJBException;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Tags are no option groups anymore: nothing may be written to the old place.
 */
public class SystemManagementTagGroupsTest {

    private final List<String> created = new ArrayList<>();
    private final SystemManagement service = new SystemManagement();

    @Before
    public void setUp() throws Exception {
        Field f = SystemManagement.class.getDeclaredField("appOptionGroupBeanFacade");
        f.setAccessible(true);
        f.set(service, Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppOptionGroupBeanFacadeLocal.class}, (p, m, a) -> {
            if ("create".equals(m.getName())) {
                created.add(((AppOptionGroupBean) a[0]).getOptionGroup());
                return null;
            }
            throw new UnsupportedOperationException(m.getName());
        }));
    }

    @Test
    public void tagGroupsAreRejected() {
        for (String group : new String[]{"archiveFile.tags", "document.tags", "address.tags", "archiveFile.tags.mv.Status", "document.tags.mv.x", "address.tags.mv.x"}) {
            assertThrows(group, EJBException.class, () -> service.createOptionGroup(option(group)));
        }
        assertTrue(created.isEmpty());
    }

    @Test
    public void otherGroupsStillWork() {
        service.createOptionGroup(option("address.title"));
        service.createOptionGroup(option("archiveFile.subjectField"));
        assertEquals(Arrays.asList("address.title", "archiveFile.subjectField"), created);
    }

    private static AppOptionGroupBean option(String group) {
        AppOptionGroupBean o = new AppOptionGroupBean();
        o.setOptionGroup(group);
        o.setValue("x");
        return o;
    }
}
