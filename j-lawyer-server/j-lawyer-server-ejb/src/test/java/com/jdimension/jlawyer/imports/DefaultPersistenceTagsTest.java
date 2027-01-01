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
package com.jdimension.jlawyer.imports;

import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.services.TaggingServiceLocal;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * The configuration import must not create a tag that the tagging service would reject, since that
 * rolls back the whole import.
 */
public class DefaultPersistenceTagsTest {

    private final List<String> imported = new ArrayList<>();
    private final DefaultPersistence persistence = new DefaultPersistence((TaggingServiceLocal) Proxy.newProxyInstance(
            getClass().getClassLoader(), new Class<?>[]{TaggingServiceLocal.class}, (p, m, a) -> {
                switch (m.getName()) {
                    case "getTagDefinitions":
                        return TagDefinition.ENTITY_CASE.equals(a[0]) ? Arrays.asList(tag("Status", true), tag("Dringend", false)) : new ArrayList<>();
                    case "importTagDefinition":
                        imported.add(a[0] + ":" + a[1]);
                        return null;
                    default:
                        throw new UnsupportedOperationException(m.getName());
                }
            }), null, null, null, null, null);

    @Test
    public void existingTagsAreFoundInAnySpellingAndKind() throws Exception {
        for (String name : new String[]{"Dringend", "dringend", " Dringend ", "Status", "status"}) {
            assertTrue(name, persistence.caseTagExists(name));
        }
        assertFalse(persistence.caseTagExists("Neu"));
        assertFalse(persistence.caseTagExists(null));
        assertFalse(persistence.documentTagExists("Dringend"));
        assertFalse(persistence.addressTagExists("Dringend"));
    }

    @Test
    public void tagsAreCreatedForTheirEntityType() throws Exception {
        persistence.createCaseTag("a");
        persistence.createDocumentTag("b");
        persistence.createAddressTag("c");
        assertEquals(Arrays.asList("case:a", "document:b", "address:c"), imported);
    }

    @Test
    public void onlySimpleTagsAreExported() throws Exception {
        assertEquals(Arrays.asList("Dringend"), persistence.getCaseTags());
    }

    private static TagDefinition tag(String name, boolean listTag) {
        TagDefinition t = new TagDefinition();
        t.setName(name);
        t.setListTag(listTag);
        return t;
    }
}
