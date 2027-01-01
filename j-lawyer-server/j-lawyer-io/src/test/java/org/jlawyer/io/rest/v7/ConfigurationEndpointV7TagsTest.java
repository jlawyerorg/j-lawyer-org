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
package org.jlawyer.io.rest.v7;

import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import com.jdimension.jlawyer.services.TaggingService;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import javax.ws.rs.core.Response;
import org.jlawyer.io.rest.tools.TaggingTestContext;
import org.jlawyer.io.rest.v7.pojo.RestfulMultiValueTagDefinitionV7;
import org.jlawyer.io.rest.v7.pojo.RestfulMultiValueTagOpV7;
import org.jlawyer.io.rest.v7.pojo.RestfulOptionV7;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * The API v7 still presents tags as option groups, although they are stored elsewhere.
 */
public class ConfigurationEndpointV7TagsTest {

    private final ConfigurationEndpointV7 endpoint = new ConfigurationEndpointV7();
    private TaggingService tagging;
    private TagDefinition urgent;
    private TagDefinition priority;
    private TagDefinitionValue high;

    @Before
    public void setUp() throws Exception {
        tagging = TaggingTestContext.install();
        urgent = tagging.createTagDefinition("case", "Dringend", false, 0xff0000);
        urgent.setSortValue(30);
        priority = tagging.createTagDefinition("case", "Prio", true, null);
        priority.setSortValue(40);
        high = tagging.addTagValue(priority.getId(), "Hoch", 0xcc0033);
        tagging.createTagDefinition("document", "Leer", true, null);
    }

    @After
    public void tearDown() {
        TaggingTestContext.uninstall();
    }

    @Test
    public void groupListContainsTagGroupsWithOptions() {
        assertEquals(Arrays.asList("address.title", "archiveFile.tags.mv.Prio", "archiveFile.tags"), ok(endpoint.getOptionGroups()));
    }

    @Test
    public void readingGroups() {
        assertEquals(Arrays.asList(urgent.getId() + "/archiveFile.tags/Dringend"), options("archiveFile.tags"));
        assertEquals(Arrays.asList(high.getId() + "/archiveFile.tags.mv.Prio/Hoch"), options("archiveFile.tags.mv.Prio"));
        assertEquals(Arrays.asList("t1/address.title/Dr."), options("address.title"));
        assertTrue(options("document.tags").isEmpty());
        assertTrue(options("document.tags.mv.Leer").isEmpty());
        assertTrue(options("address.tags.mv.unbekannt").isEmpty());
    }

    @Test
    public void creatingOptions() throws Exception {
        RestfulOptionV7 created = (RestfulOptionV7) ok(endpoint.createOption(option(null, "document.tags", "versenden")));
        assertEquals("document.tags/versenden", created.getOptionGroup() + "/" + created.getValue());
        assertEquals(created.getId(), ((RestfulOptionV7) ok(endpoint.createOption(option(null, "document.tags", "versenden")))).getId());
        assertEquals(1, options("document.tags").size());
        ok(endpoint.createOption(option(null, "address.tags.mv.Typ", "A")));
        ok(endpoint.createOption(option(null, "address.tags.mv.Typ", "B")));
        assertEquals(2, options("address.tags.mv.Typ").size());
        assertEquals(1, tagging.getTagDefinitions("address").size());
    }

    @Test
    public void renamingOptionsKeepsIdColorAndSortValueAndLeavesAssignedTagsAlone() throws Exception {
        assertEquals(urgent.getId(), ((RestfulOptionV7) ok(endpoint.renameOption(option(urgent.getId(), "archiveFile.tags", "Eilig")))).getId());
        ok(endpoint.renameOption(option(high.getId(), "archiveFile.tags.mv.Prio", "Sehr hoch")));
        assertEquals(Arrays.asList("Prio/40/null", "Eilig/30/" + 0xff0000), tags());
        assertEquals(Integer.valueOf(0xcc0033), priority.getValues().get(0).getColor());
        assertEquals("Sehr hoch", priority.getValues().get(0).getValue());
        assertTrue(TaggingTestContext.ASSIGNED_CALLS.isEmpty());
        assertEquals(404, endpoint.renameOption(option("x", "archiveFile.tags", "y")).getStatus());
    }

    @Test
    public void deletingOptions() throws Exception {
        ok(endpoint.deleteOption(option(urgent.getId(), "archiveFile.tags", null)));
        ok(endpoint.deleteOption(option(high.getId(), "archiveFile.tags.mv.Prio", null)));
        assertEquals(Arrays.asList("address.title"), ok(endpoint.getOptionGroups()));
        assertTrue(TaggingTestContext.ASSIGNED_CALLS.isEmpty());
        assertEquals(404, endpoint.deleteOption(option("x", "archiveFile.tags", null)).getStatus());
    }

    @Test
    public void multiValueDefinitions() throws Exception {
        tagging.addTagValue(priority.getId(), "gering", null);
        List<RestfulMultiValueTagDefinitionV7> defs = (List<RestfulMultiValueTagDefinitionV7>) ok(endpoint.getMultiValueTagDefinitions("case"));
        assertEquals(1, defs.size());
        assertEquals("Prio", defs.get(0).getTagName());
        assertEquals(Arrays.asList("gering", "Hoch"), defs.get(0).getValues());
        assertTrue(((List<?>) ok(endpoint.getMultiValueTagDefinitions("document"))).isEmpty());
        assertEquals(400, endpoint.getMultiValueTagDefinitions("invoice").getStatus());
    }

    @Test
    public void multiValueChangesIncludeAssignedTags() throws Exception {
        ok(endpoint.addMultiValueTagValue("case", op("Prio", "Mittel", null, null)));
        ok(endpoint.addMultiValueTagValue("case", op("Prio", "Mittel", null, null)));
        ok(endpoint.addMultiValueTagValue("case", op("Neu", "x", null, null)));
        assertEquals(2, priority.getValues().size());
        ok(endpoint.renameMultiValueTagValue("case", op("Prio", "Hoch", null, "Sehr hoch")));
        ok(endpoint.renameMultiValueTag("case", op("Prio", null, "Dringlichkeit", null)));
        ok(endpoint.removeMultiValueTagValue("case", op("Dringlichkeit", "Mittel", null, null)));
        assertEquals(Arrays.asList("Dringlichkeit/40/null", "Neu/50/null", "Dringend/30/" + 0xff0000), tags());
        assertEquals(Integer.valueOf(0xcc0033), priority.getValues().get(0).getColor());
        ok(endpoint.removeMultiValueTag("case", op("Dringlichkeit", null, null, null)));
        assertEquals(Arrays.asList("renameTagValue[Prio, Hoch, Sehr hoch]", "renameTagName[Prio, Dringlichkeit]",
                "deleteByTagNameAndTagValue[Dringlichkeit, Mittel]", "deleteByTagName[Dringlichkeit]"), TaggingTestContext.ASSIGNED_CALLS);
    }

    @Test
    public void assignedTagsWithoutDefinitionAreStillChanged() {
        ok(endpoint.renameMultiValueTag("case", op("Weg", null, "Neu", null)));
        ok(endpoint.removeMultiValueTagValue("document", op("Weg", "x", null, null)));
        ok(endpoint.removeMultiValueTag("address", op("Weg", null, null, null)));
        assertEquals(Arrays.asList("renameCaseTagName[Weg, Neu]", "deleteDocumentTagsByNameAndValue[Weg, x]", "deleteContactTagsByName[Weg]"), TaggingTestContext.ASSIGNED_CALLS);
    }

    @Test
    public void rejectedFirstValueLeavesNoEmptyListTag() throws Exception {
        for (String invalid : new String[]{"Klage, Berufung", " ", null}) {
            assertEquals(invalid, 400, endpoint.createOption(option(null, "archiveFile.tags.mv.Neu", invalid)).getStatus());
            assertEquals(409, endpoint.addMultiValueTagValue("case", op("Neu", invalid, null, null)).getStatus());
            assertEquals(409, endpoint.renameMultiValueTagValue("case", op("Neu", "x", null, invalid)).getStatus());
        }
        assertEquals(2, tagging.getTagDefinitions("case").size());
    }

    @Test
    public void removingTheLastValueFreesTheNameOfTheListTag() throws Exception {
        ok(endpoint.deleteOption(option(high.getId(), "archiveFile.tags.mv.Prio", null)));
        ok(endpoint.createOption(option(null, "archiveFile.tags", "Prio")));
        ok(endpoint.addMultiValueTagValue("case", op("Stand", "Klage", null, null)));
        ok(endpoint.removeMultiValueTagValue("case", op("Stand", "Klage", null, null)));
        ok(endpoint.createOption(option(null, "archiveFile.tags", "Stand")));
        assertTrue(tagging.getTagDefinitions("case").stream().noneMatch(TagDefinition::isListTag));
    }

    @Test
    public void renamingToAnExistingValueMergesBoth() throws Exception {
        tagging.addTagValue(priority.getId(), "Mittel", null);
        ok(endpoint.renameMultiValueTagValue("case", op("Prio", "unbekannt", null, "Hoch")));
        ok(endpoint.renameMultiValueTagValue("case", op("Prio", "Mittel", null, "Hoch")));
        assertEquals(Arrays.asList(high.getId() + "/archiveFile.tags.mv.Prio/Hoch"), options("archiveFile.tags.mv.Prio"));
        assertEquals(Integer.valueOf(0xcc0033), high.getColor());
        assertEquals(Arrays.asList("renameCaseTagValue[Prio, unbekannt, Hoch]", "renameCaseTagValue[Prio, Mittel, Hoch]"), TaggingTestContext.ASSIGNED_CALLS);
    }

    @Test
    public void renamingToAnExistingListTagMergesTheirValues() throws Exception {
        TagDefinition old = tagging.createTagDefinition("case", "Alt", true, null);
        tagging.addTagValue(old.getId(), "hoch", null);
        // a value from before the current rules
        tagging.addTagValue(old.getId(), "Mittel", 0xffcc00).setValue("Mittel, eher hoch");
        ok(endpoint.renameMultiValueTag("case", op("Alt", null, "Prio", null)));
        assertEquals(Arrays.asList("Prio/40/null", "Dringend/30/" + 0xff0000), tags());
        assertEquals(Arrays.asList("Hoch/" + 0xcc0033, "Mittel, eher hoch/" + 0xffcc00),
                priority.getSortedValues().stream().map(v -> v.getValue() + "/" + v.getColor()).collect(Collectors.toList()));
        assertEquals(Arrays.asList("renameTagValue[Alt, hoch, Hoch]", "renameTagName[Alt, Prio]"), TaggingTestContext.ASSIGNED_CALLS);
    }

    @Test
    public void invalidMultiValueRequestsAreConflicts() {
        assertEquals(409, endpoint.addMultiValueTagValue("case", op("a:b", "x", null, null)).getStatus());
        assertEquals(409, endpoint.addMultiValueTagValue("case", op("Dringend", "x", null, null)).getStatus());
        assertEquals(400, endpoint.addMultiValueTagValue("invoice", op("a", "x", null, null)).getStatus());
    }

    private List<String> tags() throws Exception {
        return tagging.getTagDefinitions("case").stream().map(t -> t.getName() + "/" + t.getSortValue() + "/" + t.getColor()).collect(Collectors.toList());
    }

    private List<String> options(String group) {
        return ((List<RestfulOptionV7>) ok(endpoint.getOptionGroup(group))).stream()
                .map(o -> o.getId() + "/" + o.getOptionGroup() + "/" + o.getValue()).collect(Collectors.toList());
    }

    private static Object ok(Response r) {
        assertEquals(String.valueOf(r.getEntity()), 200, r.getStatus());
        return r.getEntity();
    }

    private static RestfulOptionV7 option(String id, String group, String value) {
        RestfulOptionV7 o = new RestfulOptionV7();
        o.setId(id);
        o.setOptionGroup(group);
        o.setValue(value);
        return o;
    }

    private static RestfulMultiValueTagOpV7 op(String tagName, String value, String newTagName, String newValue) {
        RestfulMultiValueTagOpV7 op = new RestfulMultiValueTagOpV7();
        op.setTagName(tagName);
        op.setValue(value);
        op.setNewTagName(newTagName);
        op.setNewValue(newValue);
        return op;
    }
}
