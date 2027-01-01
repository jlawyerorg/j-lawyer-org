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
package com.jdimension.jlawyer.client.configuration;

import com.jdimension.jlawyer.persistence.TagDefinition;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * When a tag can be moved up or down in the configuration dialogs.
 */
public class TagConfigurationSupportTest {

    private final JList<TagDefinition> list = new JList<>(new TagDefinition[]{new TagDefinition(), new TagDefinition(), new TagDefinition()});

    @Test
    public void tagsAtTheEndsMoveInOneDirectionOnly() {
        assertMovable(false, false);
        list.setSelectedIndex(0);
        assertMovable(false, true);
        list.setSelectedIndex(1);
        assertMovable(true, true);
        list.setSelectedIndex(2);
        assertMovable(true, false);
    }

    @Test
    public void severalSelectedTagsCanNotBeMoved() {
        list.setSelectedIndices(new int[]{1, 2});
        assertMovable(false, false);
    }

    @Test
    public void replacingTheTagsDoesNotReportAnEmptySelectionInBetween() {
        // the buttons would be disabled for a moment and lose the focus to the next one
        list.setModel(tags("a", "b", "c"));
        list.setSelectedIndex(2);
        List<Integer> reported = new ArrayList<>();
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                reported.add(list.getSelectedIndex());
            }
        });
        TagConfigurationSupport.show(list, tags("a", "c", "b"));
        assertEquals("c", list.getSelectedValue().getId());
        assertEquals(Arrays.asList(1), reported);
        TagConfigurationSupport.show(list, tags("a", "b"));
        assertEquals(Arrays.asList(1, -1), reported);
    }

    private static DefaultListModel<TagDefinition> tags(String... ids) {
        DefaultListModel<TagDefinition> model = new DefaultListModel<>();
        for (String id : ids) {
            TagDefinition t = new TagDefinition();
            t.setId(id);
            model.addElement(t);
        }
        return model;
    }

    private void assertMovable(boolean up, boolean down) {
        assertEquals(up, TagConfigurationSupport.canMove(list, true));
        assertEquals(down, TagConfigurationSupport.canMove(list, false));
    }
}
