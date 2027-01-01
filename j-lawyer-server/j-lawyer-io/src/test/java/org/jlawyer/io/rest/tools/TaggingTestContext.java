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
package org.jlawyer.io.rest.tools;

import com.jdimension.jlawyer.persistence.AddressTagsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.AppOptionGroupBean;
import com.jdimension.jlawyer.persistence.ArchiveFileTagsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.DocumentTagsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionFacadeLocal;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import com.jdimension.jlawyer.persistence.TagDefinitionValueFacadeLocal;
import com.jdimension.jlawyer.services.AddressServiceLocal;
import com.jdimension.jlawyer.services.ArchiveFileServiceLocal;
import com.jdimension.jlawyer.services.SystemManagementLocal;
import com.jdimension.jlawyer.services.TaggingService;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.ejb.SessionContext;
import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.spi.InitialContextFactory;

/**
 * Naming context for endpoint tests: the real tagging service on top of an in-memory store, and a
 * record of the changes to assigned tags.
 */
public class TaggingTestContext implements InitialContextFactory {

    private static final Map<String, TagDefinition> DEFINITIONS = new LinkedHashMap<>();
    private static final Map<String, TagDefinitionValue> VALUES = new LinkedHashMap<>();
    public static final List<String> ASSIGNED_CALLS = new ArrayList<>();
    private static TaggingService service;
    private static String previousFactory;

    public static TaggingService install() throws Exception {
        previousFactory = System.getProperty(Context.INITIAL_CONTEXT_FACTORY);
        System.setProperty(Context.INITIAL_CONTEXT_FACTORY, TaggingTestContext.class.getName());
        DEFINITIONS.clear();
        VALUES.clear();
        ASSIGNED_CALLS.clear();
        service = new TaggingService();
        inject("definitions", TagDefinitionFacadeLocal.class, (p, m, a) -> {
            switch (m.getName()) {
                case "find":
                    return DEFINITIONS.get((String) a[0]);
                case "remove":
                    DEFINITIONS.remove(((TagDefinition) a[0]).getId());
                    return null;
                case "findByEntityType":
                    return DEFINITIONS.values().stream().filter(d -> d.getEntityType().equals(a[0])).collect(Collectors.toList());
                default:
                    DEFINITIONS.put(((TagDefinition) a[0]).getId(), (TagDefinition) a[0]);
                    return null;
            }
        });
        inject("definitionValues", TagDefinitionValueFacadeLocal.class, (p, m, a) -> {
            switch (m.getName()) {
                case "find":
                    return VALUES.get((String) a[0]);
                case "remove":
                    VALUES.remove(((TagDefinitionValue) a[0]).getId());
                    return null;
                default:
                    VALUES.put(((TagDefinitionValue) a[0]).getId(), (TagDefinitionValue) a[0]);
                    return null;
            }
        });
        inject("caseTags", ArchiveFileTagsBeanFacadeLocal.class, TaggingTestContext::record);
        inject("documentTags", DocumentTagsBeanFacadeLocal.class, TaggingTestContext::record);
        inject("addressTags", AddressTagsBeanFacadeLocal.class, TaggingTestContext::record);
        inject("caseService", ArchiveFileServiceLocal.class, TaggingTestContext::record);
        inject("addressService", AddressServiceLocal.class, TaggingTestContext::record);
        inject("context", SessionContext.class, (p, m, a) -> m.getReturnType() == boolean.class ? true : null);
        return service;
    }

    public static void uninstall() {
        if (previousFactory == null) {
            System.clearProperty(Context.INITIAL_CONTEXT_FACTORY);
        } else {
            System.setProperty(Context.INITIAL_CONTEXT_FACTORY, previousFactory);
        }
    }

    private static Object record(Object proxy, java.lang.reflect.Method m, Object[] args) {
        ASSIGNED_CALLS.add(m.getName() + Arrays.toString(args));
        return m.getReturnType() == int.class ? 1 : null;
    }

    private static void inject(String field, Class<?> type, InvocationHandler handler) throws Exception {
        Field f = TaggingService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(service, proxy(type, handler));
    }

    private static Object proxy(Class<?> type, InvocationHandler handler) {
        return Proxy.newProxyInstance(TaggingTestContext.class.getClassLoader(), new Class<?>[]{type}, handler);
    }

    @Override
    public Context getInitialContext(Hashtable<?, ?> env) {
        return (Context) proxy(Context.class, (p, m, a) -> {
            if (!"lookup".equals(m.getName())) {
                return null;
            }
            String name = String.valueOf(a[0]);
            if (name.endsWith(".TaggingServiceLocal")) {
                return service;
            }
            if (name.endsWith(".ArchiveFileServiceLocal")) {
                return proxy(ArchiveFileServiceLocal.class, TaggingTestContext::record);
            }
            if (name.endsWith(".AddressServiceLocal")) {
                return proxy(AddressServiceLocal.class, TaggingTestContext::record);
            }
            if (name.endsWith(".SystemManagementLocal")) {
                return proxy(SystemManagementLocal.class, (p2, m2, a2) -> {
                    switch (m2.getName()) {
                        case "getAllOptionGroups":
                            return Arrays.asList("address.title");
                        case "getOptionGroup":
                            return "address.title".equals(a2[0]) ? new AppOptionGroupBean[]{title()} : new AppOptionGroupBean[0];
                        default:
                            throw new UnsupportedOperationException(m2.getName());
                    }
                });
            }
            throw new NamingException(name);
        });
    }

    private static AppOptionGroupBean title() {
        AppOptionGroupBean b = new AppOptionGroupBean("t1");
        b.setOptionGroup("address.title");
        b.setValue("Dr.");
        return b;
    }
}
