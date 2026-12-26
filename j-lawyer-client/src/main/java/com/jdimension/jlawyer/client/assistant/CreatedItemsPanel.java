/*
 * Copyright (C) 2026 Jens Kutschke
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
package com.jdimension.jlawyer.client.assistant;

import com.jdimension.jlawyer.client.ui.theme.UiColors;
import com.jdimension.jlawyer.client.utils.FileUtils;
import com.jdimension.jlawyer.ui.tagging.WrapLayout;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.apache.log4j.Logger;

/**
 * Shows the cases, contacts and documents an AI tool created during a chat answer as cards in the
 * chat transcript. Clicking a card navigates to the item; document cards additionally offer to
 * show the document in its case. The cards are part of the transcript (not of the tool calls,
 * which are collapsed once an answer is finished), so they stay visible.
 */
public class CreatedItemsPanel extends JPanel {

    private static final Logger log = Logger.getLogger(CreatedItemsPanel.class.getName());

    private static final Color TEXT_MUTED = new Color(100, 116, 139);

    private static final Color CASE_ACCENT = UiColors.ACCENT;
    private static final Color CASE_TEXT = new Color(11, 89, 141);
    private static final Color CONTACT_ACCENT = new Color(151, 191, 13);
    private static final Color CONTACT_TEXT = new Color(86, 112, 4);
    private static final Color DOCUMENT_ACCENT = new Color(234, 141, 30);
    private static final Color DOCUMENT_TEXT = new Color(170, 92, 0);

    private static final int MAX_TITLE_LENGTH = 42;
    private static final int MAX_SUBTITLE_LENGTH = 48;

    /**
     * Performs the navigation when a card is clicked.
     */
    public interface Navigator {

        /**
         * Opens the item: the case, the contact or the document.
         *
         * @param item the item whose card was clicked
         */
        void open(CreatedItem item);

        /**
         * Opens the case of a document and selects the document there.
         *
         * @param item a document item
         */
        void showInCase(CreatedItem item);
    }

    /**
     * @param items the created items; duplicates (same kind and id) are shown once
     * @param navigator performs the navigation
     */
    public CreatedItemsPanel(List<CreatedItem> items, Navigator navigator) {
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setOpaque(false);
        setAlignmentX(Component.LEFT_ALIGNMENT);
        // the cards belong to an answer - align them with the assistant bubbles
        setBorder(BorderFactory.createEmptyBorder(8, AiChatMessageMarkdownPanel.ASSISTANT_BUBBLE_LEFT, 0, AiChatMessageMarkdownPanel.ASSISTANT_BUBBLE_RIGHT));

        List<CreatedItem> unique = distinct(items);

        JLabel lblHeader = new JLabel("✦ Von Ingo angelegt");
        lblHeader.setFont(lblHeader.getFont().deriveFont(Font.BOLD, lblHeader.getFont().getSize2D() - 1f));
        lblHeader.setForeground(TEXT_MUTED);
        lblHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblHeader.setBorder(BorderFactory.createEmptyBorder(0, 2, 2, 0));
        add(lblHeader);

        JPanel cards = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 4)) {
            @Override
            public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        cards.setOpaque(false);
        cards.setAlignmentX(Component.LEFT_ALIGNMENT);
        // WrapLayout adds the gaps around the cards - compensate the left one
        cards.setBorder(BorderFactory.createEmptyBorder(0, -8, 0, 0));
        for (CreatedItem item : unique) {
            cards.add(new ItemCard(item, navigator));
        }
        add(cards);
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }

    /**
     * @param items created items, possibly with duplicates (e.g. a contact created twice in one
     * answer would not happen, but a document may be reported by several calls)
     * @return the items without duplicates, in their original order
     */
    static List<CreatedItem> distinct(List<CreatedItem> items) {
        List<CreatedItem> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (items == null) {
            return result;
        }
        for (CreatedItem item : items) {
            if (item != null && item.getId() != null && seen.add(item.getKind() + ":" + item.getId())) {
                result.add(item);
            }
        }
        return result;
    }

    private static String shorten(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }

    private static Color blend(Color base, Color tint, float amount) {
        return new Color(
                Math.round(base.getRed() + (tint.getRed() - base.getRed()) * amount),
                Math.round(base.getGreen() + (tint.getGreen() - base.getGreen()) * amount),
                Math.round(base.getBlue() + (tint.getBlue() - base.getBlue()) * amount));
    }

    /**
     * A single clickable card.
     */
    private static class ItemCard extends JPanel {

        private static final int RADIUS = 12;
        private static final int SHADOW = 2;

        private final Color accent;
        private boolean hovered = false;

        ItemCard(CreatedItem item, Navigator navigator) {
            super(new BorderLayout(10, 0));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(8, 10, 8 + SHADOW, 14));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            String kicker;
            String target;
            Color textColor;
            Icon icon;
            switch (item.getKind()) {
                case CASE:
                    this.accent = CASE_ACCENT;
                    textColor = CASE_TEXT;
                    kicker = "NEUE AKTE";
                    target = "Zu Akte " + item.getTitle();
                    icon = loadIcon("/icons/folder_big.png");
                    break;
                case CONTACT:
                    this.accent = CONTACT_ACCENT;
                    textColor = CONTACT_TEXT;
                    kicker = "NEUER KONTAKT";
                    target = "Zu " + item.getTitle();
                    icon = loadIcon("/icons/vcard_big.png");
                    break;
                default:
                    this.accent = DOCUMENT_ACCENT;
                    textColor = DOCUMENT_TEXT;
                    kicker = "NEUES DOKUMENT";
                    target = "Zu " + item.getTitle();
                    icon = documentIcon(item.getTitle());
                    break;
            }

            add(new JLabel(new BadgeIcon(icon, this.accent)), BorderLayout.WEST);

            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));

            JLabel lblKicker = new JLabel(kicker);
            lblKicker.setFont(lblKicker.getFont().deriveFont(Font.BOLD, lblKicker.getFont().getSize2D() - 2f));
            lblKicker.setForeground(textColor);
            text.add(lblKicker);

            JLabel lblTarget = new JLabel(shorten(target, MAX_TITLE_LENGTH) + "  →");
            lblTarget.setFont(lblTarget.getFont().deriveFont(Font.BOLD, lblTarget.getFont().getSize2D() + 1f));
            lblTarget.setForeground(UiColors.TEXT_DARK);
            text.add(lblTarget);

            String subtitle = item.getSubtitle();
            if (subtitle != null && !subtitle.equals(item.getTitle())) {
                JLabel lblSubtitle = new JLabel(shorten(subtitle, MAX_SUBTITLE_LENGTH));
                lblSubtitle.setFont(lblSubtitle.getFont().deriveFont(lblSubtitle.getFont().getSize2D() - 1f));
                lblSubtitle.setForeground(TEXT_MUTED);
                text.add(lblSubtitle);
            }

            if (item.getKind() == CreatedItem.Kind.DOCUMENT) {
                String caseLabel = item.getCaseFileNumber() != null ? "in Akte " + item.getCaseFileNumber() + " zeigen" : "in Akte zeigen";
                JButton btnCase = new JButton(caseLabel);
                ToolCallCard.styleChipButton(btnCase);
                btnCase.addActionListener(e -> navigator.showInCase(item));
                JPanel buttonRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
                buttonRow.setOpaque(false);
                buttonRow.setAlignmentX(Component.LEFT_ALIGNMENT);
                buttonRow.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
                buttonRow.add(btnCase);
                text.add(buttonRow);
            }
            for (Component c : text.getComponents()) {
                if (c instanceof javax.swing.JComponent) {
                    ((javax.swing.JComponent) c).setAlignmentX(Component.LEFT_ALIGNMENT);
                }
            }
            add(text, BorderLayout.CENTER);

            StringBuilder tooltip = new StringBuilder("<html><b>").append(escape(target)).append("</b>");
            if (subtitle != null) {
                tooltip.append("<br>").append(escape(subtitle));
            }
            tooltip.append("<br><i>Klicken zum Öffnen</i></html>");
            setToolTipText(tooltip.toString());

            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    setHovered(true);
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    // moving onto the "show in case" button is not leaving the card
                    if (!contains(javax.swing.SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), ItemCard.this))) {
                        setHovered(false);
                    }
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    navigator.open(item);
                }
            };
            // the labels have no listeners of their own, so their mouse events reach the card
            addMouseListener(mouse);
        }

        @Override
        public Dimension getMaximumSize() {
            return getPreferredSize();
        }

        private void setHovered(boolean hovered) {
            if (this.hovered != hovered) {
                this.hovered = hovered;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            int w = getWidth();
            int h = getHeight() - SHADOW;
            if (w <= 0 || h <= 0) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // soft shadow, stronger when hovered
            int shadowOffset = this.hovered ? SHADOW : 1;
            g2.setColor(new Color(15, 23, 42, this.hovered ? 30 : 16));
            g2.fill(new RoundRectangle2D.Float(1, shadowOffset, w - 2, h, RADIUS * 2, RADIUS * 2));

            Shape shape = new RoundRectangle2D.Float(0, 0, w - 1, h - 1, RADIUS * 2, RADIUS * 2);
            g2.setPaint(new GradientPaint(0, 0, Color.WHITE, w, h, blend(Color.WHITE, this.accent, this.hovered ? 0.16f : 0.10f)));
            g2.fill(shape);

            // accent bar on the left
            g2.setClip(shape);
            g2.setColor(this.accent);
            g2.fillRect(0, 0, 4, h);
            g2.setClip(null);

            g2.setColor(this.hovered ? this.accent : blend(UiColors.SEPARATOR, this.accent, 0.35f));
            g2.draw(shape);
            g2.dispose();
            super.paintComponent(g);
        }

        private static Icon loadIcon(String resource) {
            try {
                return new ImageIcon(CreatedItemsPanel.class.getResource(resource));
            } catch (Exception ex) {
                log.debug("icon not found: " + resource, ex);
                return null;
            }
        }

        private static Icon documentIcon(String fileName) {
            try {
                return FileUtils.getInstance().getFileTypeIcon32(fileName);
            } catch (Exception ex) {
                log.debug("no file type icon for " + fileName, ex);
                return null;
            }
        }

        private static String escape(String s) {
            return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }

    /**
     * The item's icon on a tinted circle.
     */
    private static class BadgeIcon implements Icon {

        private static final int SIZE = 40;
        private static final int ICON_SIZE = 24;

        private final Image image;
        private final Icon icon;
        private final Color accent;

        BadgeIcon(Icon icon, Color accent) {
            this.accent = accent;
            if (icon instanceof ImageIcon && ((ImageIcon) icon).getImage() != null) {
                this.image = ((ImageIcon) icon).getImage().getScaledInstance(ICON_SIZE, ICON_SIZE, Image.SCALE_SMOOTH);
                this.icon = null;
            } else {
                this.image = null;
                this.icon = icon;
            }
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.setColor(new Color(this.accent.getRed(), this.accent.getGreen(), this.accent.getBlue(), 36));
            g2.fill(new Ellipse2D.Float(x, y, SIZE, SIZE));
            g2.setColor(new Color(this.accent.getRed(), this.accent.getGreen(), this.accent.getBlue(), 90));
            g2.draw(new Ellipse2D.Float(x + 0.5f, y + 0.5f, SIZE - 1, SIZE - 1));
            int offset = (SIZE - ICON_SIZE) / 2;
            if (this.image != null) {
                g2.drawImage(this.image, x + offset, y + offset, c);
            } else if (this.icon != null) {
                this.icon.paintIcon(c, g2, x + (SIZE - this.icon.getIconWidth()) / 2, y + (SIZE - this.icon.getIconHeight()) / 2);
            }
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }
    }
}
