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
package com.jdimension.jlawyer.ai.tools;

import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * The assistant tools get the same answers about tags as before they had their own entity.
 */
public class TagToolSupportTest {

    private final List<TagDefinition> definitions = Arrays.asList(tag("Priorität", true, "Niedrig", "Hoch"), tag("Dringend", false), tag("zdA \"alt\"", false));

    @Test
    public void validTags() {
        assertNull(TagToolSupport.validate("Dringend", null, definitions));
        assertNull(TagToolSupport.validate("Dringend", " ", definitions));
        assertNull(TagToolSupport.validate("Priorität", " Hoch ", definitions));
    }

    @Test
    public void simpleTagWithValue() {
        assertEquals("{\"error\": \"Etikett 'Dringend' ist ein einfaches Etikett und akzeptiert keinen Wert (tagValue). tagValue weglassen oder null setzen.\"}",
                TagToolSupport.validate("Dringend", "x", definitions));
    }

    @Test
    public void listTagWithMissingOrUnknownValue() {
        assertEquals("{\"error\": \"Etikett 'Priorität' ist ein Mehrwert-Etikett und benötigt einen tagValue.\", \"allowedValues\": [\"Hoch\", \"Niedrig\"]}",
                TagToolSupport.validate("Priorität", null, definitions));
        assertEquals("{\"error\": \"Wert 'x' ist nicht erlaubt für Etikett 'Priorität'.\", \"allowedValues\": [\"Hoch\", \"Niedrig\"]}",
                TagToolSupport.validate("Priorität", "x", definitions));
    }

    @Test
    public void unknownTagListsAvailableOnes() {
        assertEquals("{\"error\": \"Etikett 'dringend' existiert nicht.\", \"availableTags\": " + TagToolSupport.listJson(definitions) + "}",
                TagToolSupport.validate("dringend", null, definitions));
        assertEquals("{\"booleanTags\": [\"Dringend\", \"zdA \\\"alt\\\"\"], \"multiValueTags\": [{\"name\": \"Priorität\", \"values\": [\"Hoch\", \"Niedrig\"]}]}",
                TagToolSupport.listJson(definitions));
    }

    private static TagDefinition tag(String name, boolean listTag, String... values) {
        TagDefinition t = new TagDefinition();
        t.setName(name);
        t.setListTag(listTag);
        for (String v : values) {
            TagDefinitionValue value = new TagDefinitionValue();
            value.setValue(v);
            t.getValues().add(value);
        }
        return t;
    }
}
