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
package com.jdimension.jlawyer.client.desktop;

import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Tag subscriptions stored in the user settings as "name" or "name: value".
 */
public class TaggedTimerTaskFilterTest {

    @Test
    public void storedSubscriptionsAreSplitIntoNamesAndValues() {
        TaggedTimerTask.TagFilter f = TaggedTimerTask.parseFilterTags(
                new String[]{"Dringend", "Priorität: Hoch", "Priorität: Mittel", "Frist: morgen"}, Collections.singleton("Priorität"));
        assertArrayEquals(new String[]{"Dringend", "Priorität", "Frist: morgen"}, f.getNames());
        assertEquals(Collections.singleton("Priorität"), f.getValues().keySet());
        assertArrayEquals(new String[]{"Hoch", "Mittel"}, f.getValues().get("Priorität"));
    }

    @Test
    public void subscriptionsWithoutListTags() {
        TaggedTimerTask.TagFilter f = TaggedTimerTask.parseFilterTags(new String[]{"Dringend"}, Collections.emptySet());
        assertArrayEquals(new String[]{"Dringend"}, f.getNames());
        assertNull(f.getValues());
    }
}
