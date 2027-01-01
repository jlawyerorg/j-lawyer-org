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
 * Tag definitions with color and order.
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
        create("case", "Dringend", false, "#FF0000");
        create("case", "Archiviert", false, null);
        RestfulTagDefinitionV8 list = create("case", "Stand", true, null);
        ok(endpoint.createTagValue("case", list.getId(), value("offen", "#00ff00")));
        ok(endpoint.createTagValue("case", list.getId(), value("Abgeschlossen", null)));
        List<RestfulTagDefinitionV8> tags = (List<RestfulTagDefinitionV8>) ok(endpoint.getTagDefinitions("case"));
        assertEquals(Arrays.asList("Stand/true/null", "Dringend/false/#ff0000", "Archiviert/false/null"), tags.stream()
                .map(t -> t.getName() + "/" + t.isListTag() + "/" + t.getColor()).collect(Collectors.toList()));
        assertEquals(Arrays.asList("Abgeschlossen/null", "offen/#00ff00"), tags.get(0).getValues().stream()
                .map(v -> v.getValue() + "/" + v.getColor()).collect(Collectors.toList()));
    }

    @Test
    public void movingReturnsTheNewOrderAndChangingATagKeepsIt() {
        create("case", "a", false, null);
        RestfulTagDefinitionV8 b = create("case", "b", false, "#000000");
        create("case", "Liste", true, null);
        assertEquals(Arrays.asList("Liste", "b", "a"), names(endpoint.moveTagDefinition("case", b.getId(), "up")));
        ok(endpoint.updateTagDefinition("case", b.getId(), false, tag("x", false, null)));
        assertEquals(Arrays.asList("Liste", "x", "a"), names(endpoint.getTagDefinitions("case")));
        assertEquals(Arrays.asList("Liste", "a", "x"), names(endpoint.moveTagDefinition("case", b.getId(), "down")));
        assertEquals(400, endpoint.moveTagDefinition("case", b.getId(), "left").getStatus());
        assertEquals(400, endpoint.moveTagDefinition("case", b.getId(), null).getStatus());
        assertEquals(404, endpoint.moveTagDefinition("document", b.getId(), "up").getStatus());
    }

    @Test
    public void assignedTagsAreChangedOnRequestOnly() {
        RestfulTagDefinitionV8 t = create("document", "a", true, null);
        RestfulTagValueV8 v = (RestfulTagValueV8) ok(endpoint.createTagValue("document", t.getId(), value("x", null)));
        ok(endpoint.updateTagDefinition("document", t.getId(), false, tag("b", true, null)));
        ok(endpoint.updateTagValue("document", t.getId(), v.getId(), false, value("y", null)));
        assertTrue(TaggingTestContext.ASSIGNED_CALLS.isEmpty());
        ok(endpoint.updateTagDefinition("document", t.getId(), true, tag("c", true, null)));
        ok(endpoint.updateTagValue("document", t.getId(), v.getId(), true, value("z", null)));
        ok(endpoint.deleteTagValue("document", t.getId(), v.getId(), true));
        ok(endpoint.deleteTagDefinition("document", t.getId(), false));
        assertEquals(Arrays.asList("renameTagName[b, c]", "renameTagValue[c, y, z]", "deleteByTagNameAndTagValue[c, z]"), TaggingTestContext.ASSIGNED_CALLS);
        assertTrue(((List<?>) ok(endpoint.getTagDefinitions("document"))).isEmpty());
    }

    @Test
    public void unknownTagsAreNotFound() {
        RestfulTagDefinitionV8 t = create("case", "a", true, null);
        assertEquals(404, endpoint.updateTagDefinition("case", "x", false, tag("b", false, null)).getStatus());
        assertEquals(404, endpoint.updateTagDefinition("document", t.getId(), false, tag("b", false, null)).getStatus());
        assertEquals(404, endpoint.deleteTagDefinition("case", "x", false).getStatus());
        assertEquals(404, endpoint.createTagValue("case", "x", value("b", null)).getStatus());
        assertEquals(404, endpoint.updateTagValue("case", t.getId(), "x", false, value("b", null)).getStatus());
        assertEquals(404, endpoint.deleteTagValue("case", t.getId(), "x", false).getStatus());
    }

    @Test
    public void invalidRequestsAreRejected() {
        create("case", "Dringend", false, null);
        Response r = endpoint.createTagDefinition("case", tag("dringend", true, null));
        assertEquals(400, r.getStatus());
        assertTrue(String.valueOf(r.getEntity()), String.valueOf(r.getEntity()).contains("Dringend"));
        assertEquals(400, endpoint.createTagDefinition("case", tag("b", false, "rot")).getStatus());
        assertEquals(400, endpoint.createTagDefinition("case", null).getStatus());
        assertEquals(400, endpoint.createTagDefinition("invoice", tag("b", false, null)).getStatus());
        assertEquals(400, endpoint.getTagDefinitions("invoice").getStatus());
    }

    private RestfulTagDefinitionV8 create(String entityType, String name, boolean listTag, String color) {
        return (RestfulTagDefinitionV8) ok(endpoint.createTagDefinition(entityType, tag(name, listTag, color)));
    }

    private static List<String> names(Response r) {
        return ((List<RestfulTagDefinitionV8>) ok(r)).stream().map(RestfulTagDefinitionV8::getName).collect(Collectors.toList());
    }

    private static Object ok(Response r) {
        assertEquals(String.valueOf(r.getEntity()), 200, r.getStatus());
        return r.getEntity();
    }

    private static RestfulTagDefinitionV8 tag(String name, boolean listTag, String color) {
        RestfulTagDefinitionV8 t = new RestfulTagDefinitionV8();
        t.setName(name);
        t.setListTag(listTag);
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
