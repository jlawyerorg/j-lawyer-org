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
package com.jdimension.jlawyer.client.utils;

import com.jdimension.jlawyer.client.configuration.PopulateOptionsEditor;
import com.jdimension.jlawyer.client.desktop.DesktopPanel;
import com.jdimension.jlawyer.client.editors.EditorsRegistry;
import com.jdimension.jlawyer.client.editors.SaveableEditor;
import com.jdimension.jlawyer.client.editors.ThemeableEditor;
import com.jdimension.jlawyer.client.editors.addresses.AddressPanel;
import com.jdimension.jlawyer.client.editors.addresses.EditAddressDetailsPanel;
import com.jdimension.jlawyer.client.editors.addresses.ViewAddressDetailsPanel;
import com.jdimension.jlawyer.client.editors.files.ArchiveFilePanel;
import com.jdimension.jlawyer.client.editors.files.EditArchiveFileDetailsPanel;
import com.jdimension.jlawyer.client.editors.files.ViewArchiveFileDetailsPanel;
import com.jdimension.jlawyer.client.settings.UserSettings;
import com.jdimension.jlawyer.persistence.AddressBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import java.awt.Component;
import java.awt.Image;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

/**
 * Opens cases and contacts in the main editor pane, the way the global search does. The beans
 * are loaded by the caller (usually in a background thread); the show methods must run on the
 * event dispatch thread.
 */
public final class EditorNavigationUtils {

    private EditorNavigationUtils() {
    }

    /**
     * Checks whether the editor currently shown has unsaved changes and asks the user to save them.
     *
     * @param parent parent of the confirmation dialog
     * @return true if navigation may proceed, false if the user cancelled or saving failed
     */
    public static boolean checkUnsavedChanges(Component parent) {
        EditorsRegistry registry = EditorsRegistry.getInstance();
        JPanel mainPane = registry.getMainEditorsPane();
        if (mainPane != null && mainPane.getComponentCount() == 1) {
            Component currentEditor = mainPane.getComponent(0);
            if (currentEditor instanceof SaveableEditor) {
                SaveableEditor se = (SaveableEditor) currentEditor;
                if (se.isDirty()) {
                    int ret = JOptionPane.showConfirmDialog(
                            parent,
                            java.util.ResourceBundle.getBundle("com/jdimension/jlawyer/client/editors/EditorsRegistry").getString("dialog.savebeforeexit"),
                            java.util.ResourceBundle.getBundle("com/jdimension/jlawyer/client/editors/EditorsRegistry").getString("dialog.savebeforeexit.title"),
                            JOptionPane.YES_NO_CANCEL_OPTION);
                    if (ret == JOptionPane.YES_OPTION) {
                        return se.save();
                    } else {
                        return ret == JOptionPane.NO_OPTION;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Shows a case in the main editor pane: the edit or view editor, depending on the user's
     * permission to write cases.
     *
     * @param caseBean the fully loaded case
     * @param selectDocumentName name of a document to select in the case, or null
     * @return the case editor, so callers can select a specific tab afterwards
     * @throws Exception if the editor cannot be created
     */
    public static Object showCase(ArchiveFileBean caseBean, String selectDocumentName) throws Exception {
        Object editor;
        if (UserSettings.getInstance().isCurrentUserInRole(UserSettings.ROLE_WRITECASE)) {
            editor = EditorsRegistry.getInstance().getEditor(EditArchiveFileDetailsPanel.class.getName());
        } else {
            editor = EditorsRegistry.getInstance().getEditor(ViewArchiveFileDetailsPanel.class.getName());
        }
        prepareEditor(editor);
        if (selectDocumentName != null) {
            ((ArchiveFilePanel) editor).setArchiveFileDTO(caseBean, selectDocumentName);
        } else {
            ((ArchiveFilePanel) editor).setArchiveFileDTO(caseBean);
        }
        ((ArchiveFilePanel) editor).setOpenedFromEditorClass(DesktopPanel.class.getName());
        EditorsRegistry.getInstance().setMainEditorsPaneView((Component) editor);
        return editor;
    }

    /**
     * Shows a contact in the main editor pane: the edit or view editor, depending on the user's
     * permission to write contacts.
     *
     * @param address the fully loaded contact
     * @throws Exception if the editor cannot be created
     */
    public static void showContact(AddressBean address) throws Exception {
        Object editor;
        if (UserSettings.getInstance().isCurrentUserInRole(UserSettings.ROLE_WRITEADDRESS)) {
            editor = EditorsRegistry.getInstance().getEditor(EditAddressDetailsPanel.class.getName());
        } else {
            editor = EditorsRegistry.getInstance().getEditor(ViewAddressDetailsPanel.class.getName());
        }
        prepareEditor(editor);
        ((AddressPanel) editor).setAddressDTO(address);
        ((AddressPanel) editor).setOpenedFromEditorClass(DesktopPanel.class.getName());
        EditorsRegistry.getInstance().setMainEditorsPaneView((Component) editor);
    }

    private static void prepareEditor(Object editor) throws Exception {
        if (editor instanceof ThemeableEditor) {
            Object desktop = EditorsRegistry.getInstance().getEditor(DesktopPanel.class.getName());
            Image bgi = ((DesktopPanel) desktop).getBackgroundImage();
            ((ThemeableEditor) editor).setBackgroundImage(bgi);
        }
        if (editor instanceof PopulateOptionsEditor) {
            ((PopulateOptionsEditor) editor).populateOptions();
        }
    }
}
