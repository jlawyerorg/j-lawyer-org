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
package org.jlawyer.io.rest.v8;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import javax.ws.rs.core.Response;
import org.jlawyer.io.rest.tools.TaggingTestContext;
import org.jlawyer.io.rest.v8.pojo.RestfulTagDefinitionV8;
import org.jlawyer.io.rest.v8.pojo.RestfulTagValueV8;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Tag definitions with color and sort value.
 */
public class ConfigurationEndpointV8TagsTest {

    private final ConfigurationEndpointV8 endpoint = new ConfigurationEndpointV8();

    @Before
    public void setUp() throws Exception {
        TaggingTestContext.install();
    }

    @After
    public void tearDown() {
        TaggingTestContext.uninstall();
    }

    @Test
    public void definitionsInDisplayOrder() {
        create("case", "Dringend", false, 10, "#FF0000");
        create("case", "Archiviert", false, 5, null);
        RestfulTagDefinitionV8 list = create("case", "Stand", true, 99, null);
        ok(endpoint.createTagValue("case", list.getId(), value("offen", "#00ff00")));
        ok(endpoint.createTagValue("case", list.getId(), value("Abgeschlossen", null)));
        List<RestfulTagDefinitionV8> tags = (List<RestfulTagDefinitionV8>) ok(endpoint.getTagDefinitions("case"));
        assertEquals(Arrays.asList("Stand/true/99/null", "Archiviert/false/5/null", "Dringend/false/10/#ff0000"), tags.stream()
                .map(t -> t.getName() + "/" + t.isListTag() + "/" + t.getSortValue() + "/" + t.getColor()).collect(Collectors.toList()));
        assertEquals(Arrays.asList("Abgeschlossen/null", "offen/#00ff00"), tags.get(0).getValues().stream()
                .map(v -> v.getValue() + "/" + v.getColor()).collect(Collectors.toList()));
    }

    @Test
    public void sortValueIsOptional() {
        assertEquals(Integer.valueOf(5), create("case", "a", false, 5, null).getSortValue());
        RestfulTagDefinitionV8 b = create("case", "b", false, null, null);
        assertEquals(Integer.valueOf(15), b.getSortValue());
        assertEquals(Integer.valueOf(15), ((RestfulTagDefinitionV8) ok(endpoint.updateTagDefinition("case", b.getId(), false, tag("c", false, null, "#000000")))).getSortValue());
    }

    @Test
    public void assignedTagsAreChangedOnRequestOnly() {
        RestfulTagDefinitionV8 t = create("document", "a", true, null, null);
        RestfulTagValueV8 v = (RestfulTagValueV8) ok(endpoint.createTagValue("document", t.getId(), value("x", null)));
        ok(endpoint.updateTagDefinition("document", t.getId(), false, tag("b", true, null, null)));
        ok(endpoint.updateTagValue("document", t.getId(), v.getId(), false, value("y", null)));
        assertTrue(TaggingTestContext.ASSIGNED_CALLS.isEmpty());
        ok(endpoint.updateTagDefinition("document", t.getId(), true, tag("c", true, null, null)));
        ok(endpoint.updateTagValue("document", t.getId(), v.getId(), true, value("z", null)));
        ok(endpoint.deleteTagValue("document", t.getId(), v.getId(), true));
        ok(endpoint.deleteTagDefinition("document", t.getId(), false));
        assertEquals(Arrays.asList("renameTagName[b, c]", "renameTagValue[c, y, z]", "deleteByTagNameAndTagValue[c, z]"), TaggingTestContext.ASSIGNED_CALLS);
        assertTrue(((List<?>) ok(endpoint.getTagDefinitions("document"))).isEmpty());
    }

    @Test
    public void unknownTagsAreNotFound() {
        RestfulTagDefinitionV8 t = create("case", "a", true, null, null);
        assertEquals(404, endpoint.updateTagDefinition("case", "x", false, tag("b", false, null, null)).getStatus());
        assertEquals(404, endpoint.updateTagDefinition("document", t.getId(), false, tag("b", false, null, null)).getStatus());
        assertEquals(404, endpoint.deleteTagDefinition("case", "x", false).getStatus());
        assertEquals(404, endpoint.createTagValue("case", "x", value("b", null)).getStatus());
        assertEquals(404, endpoint.updateTagValue("case", t.getId(), "x", false, value("b", null)).getStatus());
        assertEquals(404, endpoint.deleteTagValue("case", t.getId(), "x", false).getStatus());
    }

    @Test
    public void invalidRequestsAreRejected() {
        create("case", "Dringend", false, null, null);
        Response r = endpoint.createTagDefinition("case", tag("dringend", true, null, null));
        assertEquals(400, r.getStatus());
        assertTrue(String.valueOf(r.getEntity()), String.valueOf(r.getEntity()).contains("Dringend"));
        assertEquals(400, endpoint.createTagDefinition("case", tag("b", false, null, "rot")).getStatus());
        assertEquals(400, endpoint.createTagDefinition("case", null).getStatus());
        assertEquals(400, endpoint.createTagDefinition("invoice", tag("b", false, null, null)).getStatus());
        assertEquals(400, endpoint.getTagDefinitions("invoice").getStatus());
    }

    private RestfulTagDefinitionV8 create(String entityType, String name, boolean listTag, Integer sortValue, String color) {
        return (RestfulTagDefinitionV8) ok(endpoint.createTagDefinition(entityType, tag(name, listTag, sortValue, color)));
    }

    private static Object ok(Response r) {
        assertEquals(String.valueOf(r.getEntity()), 200, r.getStatus());
        return r.getEntity();
    }

    private static RestfulTagDefinitionV8 tag(String name, boolean listTag, Integer sortValue, String color) {
        RestfulTagDefinitionV8 t = new RestfulTagDefinitionV8();
        t.setName(name);
        t.setListTag(listTag);
        t.setSortValue(sortValue);
        t.setColor(color);
        return t;
    }

    private static RestfulTagValueV8 value(String text, String color) {
        RestfulTagValueV8 v = new RestfulTagValueV8();
        v.setValue(text);
        v.setColor(color);
        return v;
    }
}
