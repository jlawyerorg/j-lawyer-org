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

import com.jdimension.jlawyer.client.utils.FrameUtils;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.image.BufferedImage;
import javax.swing.ImageIcon;
import themes.colors.DefaultColorTheme;
import themes.colors.HighlightPicker;

/**
 * Colors of tags and of the values of list tags.
 */
public class TagColors {

    private static final float INACTIVE_OPACITY = 0.2f;

    private TagColors() {
    }

    /**
     * @param color color of a tag
     * @return the color of the inactive tag: the given color at 20 % opacity on white
     */
    public static Color tint(Color color) {
        return new Color(blend(color.getRed()), blend(color.getGreen()), blend(color.getBlue()));
    }

    private static int blend(int channel) {
        return Math.round(INACTIVE_OPACITY * channel + (1f - INACTIVE_OPACITY) * 255f);
    }

    /**
     * @param background background color
     * @return black or white, whichever has the better contrast. That is at least 4.5:1 for any background.
     */
    public static Color textOn(Color background) {
        return contrast(background, Color.BLACK) >= contrast(background, Color.WHITE) ? Color.BLACK : Color.WHITE;
    }

    /**
     * @return the contrast ratio of two colors according to WCAG 2, from 1 to 21
     */
    public static double contrast(Color a, Color b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(Color c) {
        return 0.2126 * linear(c.getRed()) + 0.7152 * linear(c.getGreen()) + 0.0722 * linear(c.getBlue());
    }

    private static double linear(int channel) {
        double v = channel / 255d;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    /**
     * @return a copy of the icon in the given color, transparency is kept
     */
    static ImageIcon recolor(ImageIcon icon, Color color) {
        BufferedImage img = new BufferedImage(icon.getIconWidth(), icon.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.drawImage(icon.getImage(), 0, 0, null);
            g.setComposite(java.awt.AlphaComposite.SrcIn);
            g.setColor(color);
            g.fillRect(0, 0, img.getWidth(), img.getHeight());
        } finally {
            g.dispose();
        }
        return new ImageIcon(img);
    }

    /**
     * Lets the user choose a color for a tag.
     *
     * @param parent the calling dialog
     * @param current the current color, may be null
     * @return the new color, null for no color. If the dialog is cancelled, the current color.
     */
    public static Integer choose(Window parent, Integer current) {
        HighlightPicker picker = new HighlightPicker(parent, DefaultColorTheme.getTagColors());
        FrameUtils.centerDialog(picker, parent);
        picker.setVisible(true);
        return resolveChoice(picker.isConfirmed(), picker.getSelectedColor(), current);
    }

    static Integer resolveChoice(boolean confirmed, Color selected, Integer current) {
        if (!confirmed) {
            return current;
        }
        return selected == null ? null : selected.getRGB();
    }
}
