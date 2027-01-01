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

import com.jdimension.jlawyer.client.settings.ClientSettings;
import com.jdimension.jlawyer.client.utils.DesktopUtils;
import com.jdimension.jlawyer.client.utils.ServerErrorUtils;
import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import com.jdimension.jlawyer.services.TaggingServiceRemote;
import java.awt.Color;
import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import org.apache.log4j.Logger;
import themes.colors.HighlightDotIcon;

/**
 * What the configuration dialogs for simple tags and for list tags have in common.
 */
class TagConfigurationSupport {

    private static final Logger log = Logger.getLogger(TagConfigurationSupport.class.getName());

    /**
     * A change on the server.
     */
    interface Change {

        void apply(TaggingServiceRemote tagging) throws Exception;
    }

    private final Component dialog;
    private final String entityType;

    /**
     * @param dialog the calling dialog
     * @param entityType one of the entity types in TagDefinition
     */
    TagConfigurationSupport(Component dialog, String entityType) {
        this.dialog = dialog;
        this.entityType = entityType;
    }

    private static TaggingServiceRemote tagging() throws Exception {
        return JLawyerServiceLocator.getInstance(ClientSettings.getInstance().getLookupProperties()).lookupTaggingServiceRemote();
    }

    /**
     * Applies a change and tells the user if it failed.
     *
     * @return true if the change was made
     */
    boolean apply(Change change) {
        try {
            change.apply(tagging());
            return true;
        } catch (Exception ex) {
            log.error("Error changing tag definitions", ex);
            this.showError(ServerErrorUtils.getServerErrorMessage(ex));
            return false;
        }
    }

    /**
     * Loads the definitions into the cache of this client and the tags of one kind into a list. The
     * selection is kept.
     */
    void load(JList<TagDefinition> list, boolean listTags) {
        try {
            List<TagDefinition> definitions = tagging().getTagDefinitions(this.entityType);
            ClientSettings settings = ClientSettings.getInstance();
            if (TagDefinition.ENTITY_CASE.equals(this.entityType)) {
                settings.setArchiveFileTags(definitions);
            } else if (TagDefinition.ENTITY_DOCUMENT.equals(this.entityType)) {
                settings.setDocumentTags(definitions);
            } else {
                settings.setAddressTags(definitions);
            }

            DefaultListModel<TagDefinition> model = new DefaultListModel<>();
            for (TagDefinition t : definitions) {
                if (t.isListTag() == listTags) {
                    model.addElement(t);
                }
            }
            show(list, model);
        } catch (Exception ex) {
            log.error("Error loading tag definitions", ex);
            this.showError(ServerErrorUtils.getServerErrorMessage(ex));
        }
    }

    /**
     * Replaces the tags in a list and keeps the selection. Listeners are told about the result only, as
     * buttons disabled in between would pass the focus on.
     */
    static void show(JList<TagDefinition> list, DefaultListModel<TagDefinition> tags) {
        TagDefinition selected = list.getSelectedValue();
        list.setValueIsAdjusting(true);
        list.setModel(tags);
        select(list, selected == null ? null : selected.getId());
        list.setValueIsAdjusting(false);
    }

    /**
     * Selects the tag with the given ID, if there is one.
     */
    static void select(JList<TagDefinition> list, String id) {
        for (int i = 0; i < list.getModel().getSize(); i++) {
            if (list.getModel().getElementAt(i).getId().equals(id)) {
                list.setSelectedIndex(i);
                list.ensureIndexIsVisible(i);
            }
        }
    }

    /**
     * @return the trimmed new name, null if cancelled, empty or unchanged
     */
    String askName(String caption, String current) {
        String name = JOptionPane.showInputDialog(this.dialog, caption, current);
        if (name == null || name.trim().isEmpty() || name.trim().equals(current)) {
            return null;
        }
        return name.trim();
    }

    /**
     * @return true if exactly one tag is selected and has a neighbour in that direction
     */
    static boolean canMove(JList<TagDefinition> list, boolean up) {
        int[] selected = list.getSelectedIndices();
        return selected.length == 1 && (up ? selected[0] > 0 : selected[0] < list.getModel().getSize() - 1);
    }

    /**
     * Moves the selected tag one position. The tag stays selected, so that it can be moved on.
     */
    void move(JList<TagDefinition> list, boolean up) {
        if (canMove(list, up)) {
            TagDefinition tag = list.getSelectedValue();
            this.apply(tagging -> tagging.moveTagDefinition(tag.getId(), up));
            this.load(list, tag.isListTag());
            if (!canMove(list, up)) {
                // otherwise the focus passes from the disabled button to the one for the other direction
                list.requestFocusInWindow();
            }
        }
    }

    /**
     * @return true to include assigned tags, false to leave them alone, null if cancelled
     */
    Boolean askUpdateAssigned(String question, String title) {
        int response = JOptionPane.showConfirmDialog(this.dialog, question, title, JOptionPane.YES_NO_CANCEL_OPTION);
        if (response == JOptionPane.YES_OPTION) {
            return Boolean.TRUE;
        }
        return response == JOptionPane.NO_OPTION ? Boolean.FALSE : null;
    }

    void showError(String message) {
        JOptionPane.showMessageDialog(this.dialog, message, DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Opens a context menu on right click if there is a selection. The entry below the mouse is
     * selected first, unless it is part of the selection.
     */
    static void installMenu(JList<?> list, JPopupMenu menu) {
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent evt) {
                if (!SwingUtilities.isRightMouseButton(evt) || !list.isEnabled()) {
                    return;
                }
                int index = list.locationToIndex(evt.getPoint());
                if (index >= 0 && !list.isSelectedIndex(index)) {
                    list.setSelectedIndex(index);
                }
                if (!list.isSelectionEmpty()) {
                    menu.show(list, evt.getX(), evt.getY());
                }
            }
        });
    }

    /**
     * Shows simple tags and values of list tags with their color, list tags by name only.
     */
    static class Renderer extends DefaultListCellRenderer {

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof TagDefinition) {
                TagDefinition t = (TagDefinition) value;
                this.setText(t.getName());
                if (!t.isListTag()) {
                    this.setIcon(dot(t.getColor()));
                }
            } else if (value instanceof TagDefinitionValue) {
                TagDefinitionValue v = (TagDefinitionValue) value;
                this.setText(v.getValue());
                this.setIcon(dot(v.getColor()));
            }
            return this;
        }

        private static HighlightDotIcon dot(Integer color) {
            return new HighlightDotIcon(color == null ? null : new Color(color));
        }
    }
}
