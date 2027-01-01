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

import com.jdimension.jlawyer.persistence.AddressTagsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.ArchiveFileTagsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.DocumentTagsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionFacadeLocal;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import com.jdimension.jlawyer.persistence.TagDefinitionValueFacadeLocal;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.ejb.EJBAccessException;
import javax.ejb.SessionContext;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Rules for tag definitions: names, sort values, and what happens to assigned tags.
 */
public class TaggingServiceTest {

    private static final String CASE = TagDefinition.ENTITY_CASE;
    private static final String DOCUMENT = TagDefinition.ENTITY_DOCUMENT;
    private static final String ADDRESS = TagDefinition.ENTITY_ADDRESS;

    private final Map<String, TagDefinition> definitions = new LinkedHashMap<>();
    private final Map<String, TagDefinitionValue> values = new LinkedHashMap<>();
    private final List<String> assignedCalls = new ArrayList<>();
    private final Set<String> roles = new HashSet<>(Arrays.asList("adminRole"));
    private boolean rollback = false;
    private boolean failAssigned = false;
    private TaggingService service;

    @Before
    public void setUp() throws Exception {
        this.service = new TaggingService();
        inject("definitions", TagDefinitionFacadeLocal.class, (p, m, a) -> {
            switch (m.getName()) {
                case "find":
                    return definitions.get((String) a[0]);
                case "create":
                case "edit":
                    definitions.put(((TagDefinition) a[0]).getId(), (TagDefinition) a[0]);
                    return null;
                case "remove":
                    definitions.remove(((TagDefinition) a[0]).getId());
                    return null;
                case "findByEntityType":
                    return definitions.values().stream().filter(d -> d.getEntityType().equals(a[0])).collect(Collectors.toList());
                default:
                    throw new UnsupportedOperationException(m.getName());
            }
        });
        inject("definitionValues", TagDefinitionValueFacadeLocal.class, (p, m, a) -> {
            switch (m.getName()) {
                case "find":
                    return values.get((String) a[0]);
                case "create":
                case "edit":
                    values.put(((TagDefinitionValue) a[0]).getId(), (TagDefinitionValue) a[0]);
                    return null;
                case "remove":
                    values.remove(((TagDefinitionValue) a[0]).getId());
                    return null;
                default:
                    throw new UnsupportedOperationException(m.getName());
            }
        });
        inject("caseTags", ArchiveFileTagsBeanFacadeLocal.class, recorder("case"));
        inject("documentTags", DocumentTagsBeanFacadeLocal.class, recorder("document"));
        inject("addressTags", AddressTagsBeanFacadeLocal.class, recorder("address"));
        inject("caseService", ArchiveFileServiceLocal.class, recorder("caseService"));
        inject("addressService", AddressServiceLocal.class, recorder("addressService"));
        inject("context", SessionContext.class, (p, m, a) -> {
            switch (m.getName()) {
                case "isCallerInRole":
                    return roles.contains((String) a[0]);
                case "setRollbackOnly":
                    rollback = true;
                    return null;
                default:
                    throw new UnsupportedOperationException(m.getName());
            }
        });
    }

    @Test
    public void listTagsComeFirstThenSortValueThenName() throws Exception {
        create(CASE, "Dringend", false, 10);
        create(CASE, "archiviert", false, 10);
        create(CASE, "Zuerst", false, 5);
        create(CASE, "Aktentyp", true, 20);
        create(CASE, "Verfahrensstand", true, 10);
        create(DOCUMENT, "Anderes", false, 1);
        assertEquals(Arrays.asList("Verfahrensstand", "Aktentyp", "Zuerst", "archiviert", "Dringend"), names(CASE));
    }

    @Test
    public void newTagGoesToTheEndOfItsKind() throws Exception {
        assertEquals(10, service.createTagDefinition(CASE, "Erstes", false, null).getSortValue());
        create(CASE, "Zweites", false, 40);
        create(CASE, "Liste", true, 90);
        assertEquals(50, service.createTagDefinition(CASE, "Drittes", false, null).getSortValue());
        assertEquals(100, service.createTagDefinition(CASE, "Liste 2", true, null).getSortValue());
    }

    @Test
    public void tagsMoveWithinTheirKind() throws Exception {
        service.createTagDefinition(CASE, "L1", true, null);
        TagDefinition l2 = service.createTagDefinition(CASE, "L2", true, null);
        TagDefinition a = service.createTagDefinition(CASE, "a", false, null);
        service.createTagDefinition(CASE, "b", false, null);
        TagDefinition c = service.createTagDefinition(CASE, "c", false, null);
        create(DOCUMENT, "Anderes", false, 7);

        service.moveTagDefinition(c.getId(), true);
        assertEquals(Arrays.asList("L1", "L2", "a", "c", "b"), names(CASE));
        service.moveTagDefinition(c.getId(), true);
        assertEquals(Arrays.asList("L1", "L2", "c", "a", "b"), names(CASE));
        service.moveTagDefinition(a.getId(), false);
        assertEquals(Arrays.asList("L1", "L2", "c", "b", "a"), names(CASE));
        service.moveTagDefinition(l2.getId(), true);
        assertEquals(Arrays.asList("L2", "L1", "c", "b", "a"), names(CASE));

        // already at the end of their kind
        service.moveTagDefinition(a.getId(), false);
        service.moveTagDefinition(c.getId(), true);
        service.moveTagDefinition(l2.getId(), true);
        assertEquals(Arrays.asList("L2", "L1", "c", "b", "a"), names(CASE));
        assertEquals(7, service.getTagDefinitions(DOCUMENT).get(0).getSortValue());
        assertTrue(assignedCalls.isEmpty());
    }

    @Test
    public void tagsWithEqualSortValuesCanBeMoved() throws Exception {
        create(CASE, "a", false, 0);
        create(CASE, "b", false, 0);
        TagDefinition c = create(CASE, "c", false, 0);
        service.moveTagDefinition(c.getId(), true);
        assertEquals(Arrays.asList("a", "c", "b"), names(CASE));
        assertThrows(ResourceNotFoundException.class, () -> service.moveTagDefinition("x", true));
    }

    @Test
    public void namesAreUniquePerEntityTypeAcrossKinds() throws Exception {
        service.createTagDefinition(CASE, "Status", true, null);
        for (String name : new String[]{"Status", "status", " Status "}) {
            Exception ex = assertThrows(Exception.class, () -> service.createTagDefinition(CASE, name, false, null));
            assertTrue(ex.getMessage(), ex.getMessage().contains("tatus"));
        }
        assertEquals("Status", service.createTagDefinition(DOCUMENT, " Status ", false, null).getName());
    }

    @Test
    public void invalidNamesAndEntityTypesAreRejected() {
        for (String name : new String[]{null, "", "  ", "a:b", "a=b", "a,b"}) {
            assertThrows(Exception.class, () -> service.createTagDefinition(CASE, name, true, null));
        }
        assertThrows(Exception.class, () -> service.createTagDefinition(CASE, " ", false, null));
        assertThrows(Exception.class, () -> service.createTagDefinition("invoice", "x", false, null));
        assertThrows(Exception.class, () -> service.getTagDefinitions("invoice"));
        assertTrue(definitions.isEmpty());
    }

    @Test
    public void simpleTagsMayContainSpecialCharactersAsBefore() throws Exception {
        assertEquals("korr. > ausf.: a, b", service.createTagDefinition(DOCUMENT, "korr. > ausf.: a, b", false, null).getName());
    }

    @Test
    public void existingInvalidNamesDoNotBlockOtherChanges() throws Exception {
        TagDefinition tag = service.createTagDefinition(CASE, "Stand", true, null);
        tag.setName("a, b");
        TagDefinitionValue value = service.addTagValue(tag.getId(), "x", null);
        value.setValue("Klage, Berufung");

        assertEquals("a, b", service.updateTagDefinition(copy(tag), false).getName());
        service.createTagDefinition(CASE, "Prio", true, null);
        service.moveTagDefinition(tag.getId(), false);
        assertEquals(Arrays.asList("Prio", "a, b"), names(CASE));

        TagDefinitionValue changedValue = copy(value);
        changedValue.setColor(0xff0000);
        assertEquals(Integer.valueOf(0xff0000), service.updateTagValue(changedValue, false).getColor());
    }

    @Test
    public void withoutANameOnlyTheOtherAttributesChange() throws Exception {
        TagDefinition tag = service.createTagDefinition(CASE, "Dringend", false, null);
        TagDefinitionValue value = service.addTagValue(service.createTagDefinition(CASE, "Stand", true, null).getId(), "Klage", null);
        TagDefinition changed = new TagDefinition();
        changed.setId(tag.getId());
        changed.setColor(0x00ff00);
        TagDefinition result = service.updateTagDefinition(changed, true);
        assertEquals("Dringend/10/" + 0x00ff00, result.getName() + "/" + result.getSortValue() + "/" + result.getColor());

        TagDefinitionValue changedValue = new TagDefinitionValue();
        changedValue.setId(value.getId());
        changedValue.setColor(0xff0000);
        TagDefinitionValue resultValue = service.updateTagValue(changedValue, true);
        assertEquals("Klage/" + 0xff0000, resultValue.getValue() + "/" + resultValue.getColor());
        assertTrue(assignedCalls.isEmpty());
    }

    @Test
    public void renameKeepsColorSortValueAndId() throws Exception {
        TagDefinition tag = service.createTagDefinition(CASE, "Alt", false, 0x00ff00);
        tag.setSortValue(30);
        TagDefinition changed = copy(tag);
        changed.setName("Neu");
        changed.setSortValue(5);
        TagDefinition result = service.updateTagDefinition(changed, false);
        assertEquals(tag.getId(), result.getId());
        assertEquals("Neu", result.getName());
        assertEquals(30, result.getSortValue());
        assertEquals(Integer.valueOf(0x00ff00), result.getColor());
        assertTrue(assignedCalls.isEmpty());
    }

    @Test
    public void renameToOwnNameInOtherCaseIsAllowedButNotToAnotherTag() throws Exception {
        TagDefinition tag = service.createTagDefinition(CASE, "dringend", false, null);
        service.createTagDefinition(CASE, "Archiv", false, null);
        TagDefinition changed = copy(tag);
        changed.setName("Dringend");
        assertEquals("Dringend", service.updateTagDefinition(changed, false).getName());
        changed.setName("archiv");
        assertThrows(Exception.class, () -> service.updateTagDefinition(changed, true));
        assertEquals("Dringend", definitions.get(tag.getId()).getName());
        assertTrue(assignedCalls.isEmpty());
    }

    @Test
    public void renamingAssignedSimpleTagsKeepsHistoryAndEvents() throws Exception {
        rename(CASE, false);
        rename(DOCUMENT, false);
        rename(ADDRESS, false);
        assertEquals(Arrays.asList("caseService.renameTag[Alt, Neu]", "caseService.renameDocumentTag[Alt, Neu]", "addressService.renameTag[Alt, Neu]"), assignedCalls);
    }

    @Test
    public void renamingAssignedListTags() throws Exception {
        rename(CASE, true);
        rename(DOCUMENT, true);
        rename(ADDRESS, true);
        assertEquals(Arrays.asList("case.renameTagName[Alt, Neu]", "document.renameTagName[Alt, Neu]", "address.renameTagName[Alt, Neu]"), assignedCalls);
    }

    @Test
    public void unchangedNameDoesNotTouchAssignedTags() throws Exception {
        TagDefinition tag = service.createTagDefinition(CASE, "Alt", false, null);
        TagDefinition changed = copy(tag);
        changed.setColor(1);
        service.updateTagDefinition(changed, true);
        assertTrue(assignedCalls.isEmpty());
    }

    @Test
    public void removingWithAndWithoutAssignedTags() throws Exception {
        TagDefinition first = service.createTagDefinition(CASE, "Erstes", false, null);
        TagDefinition second = service.createTagDefinition(DOCUMENT, "Zweites", true, null);
        service.removeTagDefinition(first.getId(), false);
        assertTrue(assignedCalls.isEmpty());
        service.removeTagDefinition(second.getId(), true);
        assertEquals(Arrays.asList("document.deleteByTagName[Zweites]"), assignedCalls);
        assertTrue(definitions.isEmpty());
    }

    @Test
    public void valuesOfListTags() throws Exception {
        TagDefinition tag = service.createTagDefinition(CASE, "Priorität", true, 0xff0000);
        assertNull("list tags have no color of their own", tag.getColor());
        TagDefinitionValue high = service.addTagValue(tag.getId(), " Hoch ", 0xff0000);
        service.addTagValue(tag.getId(), "gering", null);
        assertEquals("Hoch", high.getValue());
        assertThrows(Exception.class, () -> service.addTagValue(tag.getId(), "hoch", null));
        assertThrows(Exception.class, () -> service.addTagValue(tag.getId(), "a:b", null));
        assertEquals(Arrays.asList("gering", "Hoch"), definitions.get(tag.getId()).getSortedValues().stream().map(TagDefinitionValue::getValue).collect(Collectors.toList()));

        TagDefinitionValue changed = copy(high);
        changed.setValue("Sehr hoch");
        TagDefinitionValue result = service.updateTagValue(changed, true);
        assertEquals(Integer.valueOf(0xff0000), result.getColor());
        service.removeTagValue(high.getId(), true);
        assertEquals(Arrays.asList("case.renameTagValue[Priorität, Hoch, Sehr hoch]", "case.deleteByTagNameAndTagValue[Priorität, Sehr hoch]"), assignedCalls);
        assertEquals(1, definitions.get(tag.getId()).getValues().size());
    }

    @Test
    public void simpleTagsHaveNoValues() throws Exception {
        TagDefinition tag = service.createTagDefinition(CASE, "Dringend", false, null);
        assertThrows(Exception.class, () -> service.addTagValue(tag.getId(), "x", null));
    }

    @Test
    public void unknownIdsAreRejected() {
        TagDefinition unknown = new TagDefinition();
        unknown.setId("gibt es nicht");
        unknown.setName("x");
        assertThrows(Exception.class, () -> service.updateTagDefinition(unknown, false));
        assertThrows(Exception.class, () -> service.removeTagDefinition("gibt es nicht", false));
        assertThrows(Exception.class, () -> service.removeTagValue("gibt es nicht", false));
    }

    @Test
    public void changingAssignedTagsRequiresAdministrator() throws Exception {
        TagDefinition tag = service.createTagDefinition(CASE, "Alt", true, null);
        TagDefinitionValue value = service.addTagValue(tag.getId(), "x", null);
        roles.clear();
        TagDefinition changed = copy(tag);
        changed.setName("Neu");
        TagDefinitionValue changedValue = copy(value);
        changedValue.setValue("y");
        assertThrows(EJBAccessException.class, () -> service.updateTagDefinition(changed, true));
        assertThrows(EJBAccessException.class, () -> service.removeTagDefinition(tag.getId(), true));
        assertThrows(EJBAccessException.class, () -> service.updateTagValue(changedValue, true));
        assertThrows(EJBAccessException.class, () -> service.removeTagValue(value.getId(), true));
        assertEquals("Alt", definitions.get(tag.getId()).getName());
        assertEquals("x", values.get(value.getId()).getValue());
        assertTrue(assignedCalls.isEmpty());
        assertEquals("Neu", service.updateTagDefinition(changed, false).getName());
    }

    @Test
    public void failureWithAssignedTagsRollsBack() throws Exception {
        TagDefinition tag = service.createTagDefinition(CASE, "Alt", false, null);
        TagDefinition changed = copy(tag);
        changed.setName("Neu");
        failAssigned = true;
        assertThrows(Exception.class, () -> service.updateTagDefinition(changed, true));
        assertTrue(rollback);
    }

    private TagDefinition create(String entityType, String name, boolean listTag, int sortValue) throws Exception {
        TagDefinition tag = service.createTagDefinition(entityType, name, listTag, null);
        tag.setSortValue(sortValue);
        return tag;
    }

    private List<String> names(String entityType) throws Exception {
        return service.getTagDefinitions(entityType).stream().map(TagDefinition::getName).collect(Collectors.toList());
    }

    private void rename(String entityType, boolean listTag) throws Exception {
        TagDefinition changed = copy(service.createTagDefinition(entityType, "Alt", listTag, null));
        changed.setName("Neu");
        service.updateTagDefinition(changed, true);
    }

    private static TagDefinition copy(TagDefinition t) {
        TagDefinition c = new TagDefinition();
        c.setId(t.getId());
        c.setEntityType(t.getEntityType());
        c.setName(t.getName());
        c.setListTag(t.isListTag());
        c.setSortValue(t.getSortValue());
        c.setColor(t.getColor());
        return c;
    }

    private static TagDefinitionValue copy(TagDefinitionValue v) {
        TagDefinitionValue c = new TagDefinitionValue();
        c.setId(v.getId());
        c.setValue(v.getValue());
        c.setColor(v.getColor());
        return c;
    }

    private InvocationHandler recorder(String name) {
        return (p, m, a) -> {
            if (failAssigned) {
                throw new Exception("failed");
            }
            assignedCalls.add(name + "." + m.getName() + Arrays.toString(a));
            return m.getReturnType() == int.class ? 1 : null;
        };
    }

    private <T> void inject(String field, Class<T> type, InvocationHandler handler) throws Exception {
        Field f = TaggingService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(this.service, Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
