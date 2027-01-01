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
package com.jdimension.jlawyer.ui.tagging;

import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Order and lookup of the configured tags.
 */
public class ConfiguredTagsTest {

    static TagDefinition tag(String name, int sortValue, Integer color) {
        TagDefinition t = new TagDefinition();
        t.setId(name);
        t.setName(name);
        t.setSortValue(sortValue);
        t.setColor(color);
        return t;
    }

    static TagDefinition listTag(String name, int sortValue, String... values) {
        TagDefinition t = tag(name, sortValue, null);
        t.setListTag(true);
        List<TagDefinitionValue> list = new ArrayList<>();
        for (String v : values) {
            TagDefinitionValue value = new TagDefinitionValue();
            value.setId(name + v);
            value.setValue(v);
            list.add(value);
        }
        t.setValues(list);
        return t;
    }

    private final ConfiguredTags tags = new ConfiguredTags(Arrays.asList(
            tag("Dringend", 10, null), listTag("Aktentyp", 20, "Zivil"), tag("Archiviert", 20, null),
            tag("alt", 10, null), listTag("Verfahrensstand", 10, "Klage", "Beratung", "abgeschlossen")));

    @Test
    public void tagsAreOrderedBySortValueThenName() {
        assertEquals(Arrays.asList("Verfahrensstand", "Aktentyp"), new ArrayList<>(tags.getListTagNames()));
        assertEquals(Arrays.asList("alt", "Dringend", "Archiviert"), tags.getSimpleTagNames());
    }

    @Test
    public void assignedTagsWithoutDefinitionComeLast() {
        assertEquals(Arrays.asList("alt", "Dringend", "Archiviert", "aaa", "Bbb"),
                tags.getSimpleTagNames(Arrays.asList("Bbb", "Dringend", "aaa", "Verfahrensstand", "Bbb")));
    }

    @Test
    public void valuesAreAlphabetical() {
        assertEquals(Arrays.asList("abgeschlossen", "Beratung", "Klage"), tags.getValues("Verfahrensstand"));
        assertTrue(tags.getValues("Dringend").isEmpty());
        assertTrue(tags.getValues("unbekannt").isEmpty());
    }

    @Test
    public void filterEntriesAreAlphabeticalByDisplayText() {
        assertEquals(Arrays.asList("Aktentyp: Zivil", "Archiviert", "Dringend", "Verfahrensstand: abgeschlossen", "Verfahrensstand: Beratung", "Verfahrensstand: Klage"),
                tags.getFilterEntries(Arrays.asList("Dringend", "Verfahrensstand", "Archiviert")));
        assertEquals(4, tags.getFilterEntries(null).size());
    }

    @Test
    public void noDefinitions() {
        ConfiguredTags none = new ConfiguredTags(null);
        assertTrue(none.getListTagNames().isEmpty());
        assertEquals(Collections.singletonList("x"), none.getSimpleTagNames(Collections.singletonList("x")));
        assertFalse(none.createSimpleTag("x", null).hasTagColor());
    }
}
