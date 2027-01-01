/*
 * Copyright (C) 2027 Jens Kutschke
 *
 * This file is part of j-lawyer.org.
 *
 * j-lawyer.org is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * j-lawyer.org is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with j-lawyer.org.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.jdimension.jlawyer.ui.tagging;

import com.formdev.flatlaf.FlatIntelliJLaf;
import com.jdimension.jlawyer.persistence.TagDefinition;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.BeforeClass;
import org.junit.Test;
import themes.colors.DefaultColorTheme;
import static org.junit.Assert.*;

/**
 * Colors of tags.
 */
public class TagColorsTest {

    private static final Color RED = new Color(0xCC0033);
    private static final Color YELLOW = new Color(0xFFCC00);

    @BeforeClass
    public static void setUpClass() {
        FlatIntelliJLaf.setup();
    }

    @Test
    public void everyPaletteColorIsReadable() {
        for (Color c : DefaultColorTheme.getTagColors()) {
            assertTrue(c + " opaque", TagColors.contrast(c, TagColors.textOn(c)) >= 4.5);
            assertTrue(c + " tinted", TagColors.contrast(TagColors.tint(c), TagColors.textOn(TagColors.tint(c))) >= 4.5);
        }
    }

    @Test
    public void paletteIsTheHighlightPaletteWithoutWhite() {
        assertFalse(DefaultColorTheme.getTagColors().contains(Color.WHITE));
        assertEquals(DefaultColorTheme.getHighlightColors().size() - 1, DefaultColorTheme.getTagColors().size());
        assertTrue(DefaultColorTheme.getHighlightColors().contains(Color.WHITE));
    }

    @Test
    public void tintHasTwentyPercentOpacityOnWhite() {
        assertEquals(new Color(204, 204, 204), TagColors.tint(Color.BLACK));
        assertEquals(new Color(245, 204, 214), TagColors.tint(RED));
    }

    @Test
    public void closingThePickerKeepsTheColor() {
        assertEquals(Integer.valueOf(1), TagColors.resolveChoice(false, null, 1));
        assertNull(TagColors.resolveChoice(false, null, null));
    }

    @Test
    public void choiceAndResetReplaceTheColor() {
        assertEquals(Integer.valueOf(RED.getRGB()), TagColors.resolveChoice(true, RED, 1));
        assertNull(TagColors.resolveChoice(true, null, 1));
    }

    @Test
    public void tagsGetTheirConfiguredColors() {
        ConfiguredTags tags = new ConfiguredTags(java.util.Arrays.asList(ConfiguredTagsTest.tag("a", 10, RED.getRGB()), ConfiguredTagsTest.tag("b", 20, null)));
        assertTrue(tags.createSimpleTag("a", null).hasTagColor());
        assertEquals(TagColors.tint(RED), background(tags.createSimpleTag("a", null)));
        assertFalse(tags.createSimpleTag("b", null).hasTagColor());
    }

    @Test
    public void enablingATagWithoutColorKeepsItsTextColor() {
        TagToggleButton tb = new TagToggleButton("Dringend", null);
        tb.setForeground(DefaultColorTheme.COLOR_LOGO_GREEN);
        tb.setEnabled(true);
        assertEquals(DefaultColorTheme.COLOR_LOGO_GREEN, tb.getForeground());
    }

    @Test
    public void simpleTagUsesItsColor() {
        TagToggleButton tb = new TagToggleButton("Dringend", null);
        tb.setTagColor(RED);
        assertEquals(TagColors.tint(RED), background(tb));
        assertEquals(Color.BLACK, tb.getForeground());
        tb.setSelected(true);
        assertEquals(RED, background(tb));
        assertEquals(Color.WHITE, tb.getForeground());
        assertIconColor(Color.WHITE, tb);
        tb.setSelected(false);
        assertEquals(TagColors.tint(RED), background(tb));
        assertEquals(Color.BLACK, tb.getForeground());
    }

    @Test
    public void colorCanBeSetOnAnActiveTag() {
        TagToggleButton tb = new TagToggleButton("Dringend", null);
        tb.setSelected(true);
        tb.setTagColor(YELLOW);
        assertEquals(YELLOW, background(tb));
        assertEquals(Color.BLACK, tb.getForeground());
        assertIconColor(Color.BLACK, tb);
    }

    @Test
    public void simpleTagWithoutColorAndDisabledTagsLookAsBefore() {
        for (boolean selected : new boolean[]{true, false}) {
            TagToggleButton before = new TagToggleButton("Dringend", null);
            before.setSelected(selected);
            TagToggleButton tb = new TagToggleButton("Dringend", null);
            tb.setTagColor(null);
            tb.setSelected(selected);
            assertSameImage(before, tb);

            before.setEnabled(false);
            TagToggleButton colored = new TagToggleButton("Dringend", null);
            colored.setTagColor(RED);
            colored.setSelected(selected);
            colored.setEnabled(false);
            assertSameImage(before, colored);
            colored.setEnabled(true);
            assertEquals(selected ? RED : TagColors.tint(RED), background(colored));
        }
    }

    @Test
    public void listTagFollowsTheSelectedValue() {
        MultiValueTag t = listTag();
        assertEquals(Color.WHITE, t.getBackground());
        t.setSelectedValue("Hoch");
        assertEquals(RED, t.getBackground());
        assertEquals(Color.WHITE, t.getTextColor());
        t.setSelectedValue("Mittel");
        assertEquals(YELLOW, t.getBackground());
        assertEquals(Color.BLACK, t.getTextColor());
        t.setSelectedValue("Niedrig");
        assertEquals(DefaultColorTheme.COLOR_LOGO_BLUE, t.getBackground());
        assertEquals(Color.WHITE, t.getTextColor());
        t.setSelectedValue(null);
        assertEquals(Color.WHITE, t.getBackground());
    }

    @Test
    public void disabledListTagHasNoColor() {
        MultiValueTag t = listTag();
        t.setSelectedValue("Hoch");
        t.setEnabled(false);
        assertEquals(Color.WHITE, t.getBackground());
        t.setValueColors(Collections.emptyMap());
        assertEquals(Color.WHITE, t.getBackground());
    }

    private static MultiValueTag listTag() {
        TagDefinition t = ConfiguredTagsTest.listTag("Prio", 10, "Hoch", "Mittel", "Niedrig");
        t.getValues().get(0).setColor(RED.getRGB());
        t.getValues().get(1).setColor(YELLOW.getRGB());
        return new ConfiguredTags(Collections.singletonList(t)).createListTag("Prio");
    }

    private static BufferedImage paint(TagToggleButton tb) {
        tb.setSize(tb.getPreferredSize());
        tb.doLayout();
        BufferedImage img = new BufferedImage(tb.getWidth(), tb.getHeight(), BufferedImage.TYPE_INT_RGB);
        tb.paint(img.getGraphics());
        return img;
    }

    /** Painted background, taken between the top border and the text. */
    private static Color background(TagToggleButton tb) {
        BufferedImage img = paint(tb);
        return new Color(img.getRGB(img.getWidth() / 2, 4));
    }

    /** The opaque pixels of the icon file have alpha 253, so the painted color differs by up to 2 per channel. */
    private static void assertIconColor(Color expected, TagToggleButton tb) {
        Color c = iconColor(tb);
        assertEquals(expected.getRed(), c.getRed(), 2);
        assertEquals(expected.getGreen(), c.getGreen(), 2);
        assertEquals(expected.getBlue(), c.getBlue(), 2);
    }

    /** Color of the check mark as painted: the most frequent color of the icon area apart from the background. */
    private static Color iconColor(TagToggleButton tb) {
        BufferedImage img = paint(tb);
        Color bg = background(tb);
        Map<Color, Integer> counts = new HashMap<>();
        int w = tb.getIcon().getIconWidth();
        int left = tb.getInsets().left;
        for (int y = 6; y < img.getHeight() - 6; y++) {
            for (int x = left; x < left + w; x++) {
                Color c = new Color(img.getRGB(x, y));
                if (!c.equals(bg)) {
                    counts.merge(c, 1, Integer::sum);
                }
            }
        }
        return Collections.max(counts.entrySet(), Map.Entry.comparingByValue()).getKey();
    }

    private static void assertSameImage(TagToggleButton expected, TagToggleButton actual) {
        BufferedImage a = paint(expected);
        BufferedImage b = paint(actual);
        assertEquals(a.getWidth(), b.getWidth());
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                assertEquals("pixel " + x + "," + y, a.getRGB(x, y), b.getRGB(x, y));
            }
        }
    }
}
