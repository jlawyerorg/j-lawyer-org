/*
 *                     GNU AFFERO GENERAL PUBLIC LICENSE
 *                        Version 3, 19 November 2007
 */
package com.jdimension.jlawyer.client.utils;

import com.jdimension.jlawyer.client.editors.EditorsRegistry;
import com.jdimension.jlawyer.client.processing.ProgressIndicator;
import com.jdimension.jlawyer.client.processing.ProgressableAction;
import com.jdimension.jlawyer.client.settings.ClientSettings;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Window;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.apache.log4j.Logger;

/**
 * Saves one or more message attachments (e-mail, beA) to the local file system.
 *
 * A single attachment is saved via a file save dialog. Several attachments are saved into one
 * directory chosen by the user, name conflicts are resolved interactively before any content is
 * loaded, and loading / writing runs in the background with a progress indicator.
 */
public final class AttachmentSaveHelper {

    private static final Logger log = Logger.getLogger(AttachmentSaveHelper.class.getName());

    private static final String OPT_OVERWRITE = "Überschreiben";
    private static final String OPT_RENAME = "Umbenennen";
    private static final String OPT_SKIP = "Überspringen";
    private static final String OPT_CANCEL = "Abbrechen";

    /**
     * Provides the binary content of the attachment at the given index of the list passed to
     * {@link #saveAttachmentsLocally(Component, List, AttachmentContentProvider)}. May be called from
     * a background thread.
     */
    @FunctionalInterface
    public interface AttachmentContentProvider {

        byte[] load(int index) throws Exception;
    }

    private static final class SaveTarget {

        private final int index;
        private final String attachmentName;
        private final File file;

        private SaveTarget(int index, String attachmentName, File file) {
            this.index = index;
            this.attachmentName = attachmentName;
            this.file = file;
        }
    }

    private AttachmentSaveHelper() {
    }

    /**
     * Saves the given attachments locally. Must be called on the event dispatch thread.
     *
     * @param parent parent component for dialogs
     * @param names attachment names, in the same order as the indexes passed to the provider
     * @param provider loads the content of an attachment
     */
    public static void saveAttachmentsLocally(Component parent, List<String> names, AttachmentContentProvider provider) {
        if (names == null || names.isEmpty()) {
            return;
        }
        if (names.size() == 1) {
            saveSingle(parent, names.get(0), provider);
        } else {
            saveMultiple(parent, names, provider);
        }
    }

    private static void saveSingle(Component parent, String name, AttachmentContentProvider provider) {
        JCheckBox chkOpenFolder = createOpenFolderCheckBox();
        File f = null;
        while (f == null) {
            JFileChooser chooser = FileChooserUtils.createFileChooser();
            chooser.setAccessory(wrapAccessory(chkOpenFolder));
            chooser.setSelectedFile(new File(toLocalFileName(name)));
            int result = chooser.showSaveDialog(parent);
            if (result != JFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
                return;
            }
            FileChooserUtils.rememberDirectory(chooser);
            File selected = chooser.getSelectedFile();
            if (selected.exists()) {
                int response = JOptionPane.showConfirmDialog(parent, "Die Datei existiert bereits. Überschreiben?", "Datei überschreiben", JOptionPane.YES_NO_OPTION);
                if (response != JOptionPane.YES_OPTION) {
                    continue;
                }
            }
            f = selected;
        }
        boolean openFolder = rememberOpenFolder(chkOpenFolder);

        try {
            byte[] data = provider.load(0);
            if (data == null) {
                throw new Exception("Inhalt des Anhangs konnte nicht geladen werden");
            }
            try (FileOutputStream fOut = new FileOutputStream(f)) {
                fOut.write(data);
            }
        } catch (Exception ex) {
            log.error("Error saving attachment " + name, ex);
            JOptionPane.showMessageDialog(parent, "Fehler beim Speichern des Anhangs (fehlende Berechtigungen oder unzulässige Zeichen im Namen): " + ex.getMessage(), DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (openFolder) {
            DesktopUtils.openFileManager(f.getAbsoluteFile().getParentFile());
        }
    }

    private static void saveMultiple(Component parent, List<String> names, AttachmentContentProvider provider) {
        JCheckBox chkOpenFolder = createOpenFolderCheckBox();
        JFileChooser chooser = FileChooserUtils.createFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setDialogTitle("Zielverzeichnis für " + names.size() + " Anhänge wählen");
        chooser.setAccessory(wrapAccessory(chkOpenFolder));
        if (chooser.showDialog(parent, "Speichern") != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File dir = chooser.getSelectedFile();
        if (dir == null || !dir.isDirectory()) {
            dir = chooser.getCurrentDirectory();
        }
        if (dir == null || !dir.isDirectory()) {
            JOptionPane.showMessageDialog(parent, "Das gewählte Verzeichnis existiert nicht.", DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
            return;
        }
        FileChooserUtils.rememberDirectory(chooser);
        final boolean openFolder = rememberOpenFolder(chkOpenFolder);
        final File targetDir = dir;

        // resolve all conflicts up front, so the background part runs without user interaction
        List<SaveTarget> targets = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        Set<String> planned = new HashSet<>();
        String rememberedDecision = null;
        for (int i = 0; i < names.size(); i++) {
            String fileName = toLocalFileName(names.get(i));
            boolean conflict = new File(targetDir, fileName).exists() || planned.contains(key(fileName));
            if (conflict) {
                String decision = rememberedDecision;
                if (decision == null) {
                    JCheckBox chkForAll = new JCheckBox("für alle weiteren Konflikte übernehmen");
                    JPanel msg = new JPanel(new BorderLayout(0, 8));
                    msg.add(new JLabel("<html>Die Datei <b>" + escapeHtml(fileName) + "</b> existiert bereits im Zielverzeichnis<br>oder wird von einem anderen markierten Anhang belegt.</html>"), BorderLayout.CENTER);
                    msg.add(chkForAll, BorderLayout.SOUTH);
                    Object[] options = {OPT_OVERWRITE, OPT_RENAME, OPT_SKIP, OPT_CANCEL};
                    int choice = JOptionPane.showOptionDialog(parent, msg, "Datei existiert bereits", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, OPT_RENAME);
                    if (choice < 0 || choice == 3) {
                        return;
                    }
                    decision = (String) options[choice];
                    if (chkForAll.isSelected()) {
                        rememberedDecision = decision;
                    }
                }
                if (OPT_SKIP.equals(decision)) {
                    skipped.add(names.get(i));
                    continue;
                }
                if (OPT_RENAME.equals(decision)) {
                    fileName = nextFreeName(fileName, candidate -> new File(targetDir, candidate).exists() || planned.contains(key(candidate)));
                }
            }
            planned.add(key(fileName));
            targets.add(new SaveTarget(i, names.get(i), new File(targetDir, fileName)));
        }

        if (targets.isEmpty()) {
            showSummary(parent, 0, skipped, new ArrayList<>());
            return;
        }

        final List<String> failed = new ArrayList<>();
        final int[] savedCount = {0};
        ProgressIndicator indicator = createIndicator(parent);
        ProgressableAction action = new ProgressableAction(indicator, false) {
            @Override
            public int getMax() {
                return targets.size();
            }

            @Override
            public int getMin() {
                return 0;
            }

            @Override
            public boolean execute() throws Exception {
                for (SaveTarget t : targets) {
                    if (isCancelled()) {
                        break;
                    }
                    progress("Speichere " + t.attachmentName + "...");
                    try {
                        byte[] data = provider.load(t.index);
                        if (data == null) {
                            throw new Exception("Inhalt konnte nicht geladen werden");
                        }
                        try (FileOutputStream fOut = new FileOutputStream(t.file)) {
                            fOut.write(data);
                        }
                        savedCount[0]++;
                    } catch (Exception ex) {
                        log.error("Error saving attachment " + t.attachmentName + " to " + t.file.getAbsolutePath(), ex);
                        failed.add(t.attachmentName + ": " + ex.getMessage());
                    }
                }
                return true;
            }

            @Override
            protected void afterIndicatorClosed(boolean succeeded) {
                int notProcessed = targets.size() - savedCount[0] - failed.size();
                if (notProcessed > 0) {
                    skipped.add(notProcessed + " weitere(r) Anhang/Anhänge (abgebrochen)");
                }
                if (!skipped.isEmpty() || !failed.isEmpty()) {
                    showSummary(parent, savedCount[0], skipped, failed);
                }
                if (openFolder && savedCount[0] > 0) {
                    DesktopUtils.openFileManager(targetDir);
                }
            }
        };
        action.start();
    }

    private static void showSummary(Component parent, int saved, List<String> skipped, List<String> failed) {
        StringBuilder sb = new StringBuilder();
        sb.append(saved).append(" Anhang/Anhänge gespeichert.");
        if (!skipped.isEmpty()) {
            sb.append("\n\nÜbersprungen:");
            for (String s : skipped) {
                sb.append("\n  - ").append(s);
            }
        }
        if (!failed.isEmpty()) {
            sb.append("\n\nFehlgeschlagen:");
            for (String s : failed) {
                sb.append("\n  - ").append(s);
            }
        }
        int type = failed.isEmpty() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE;
        JOptionPane.showMessageDialog(parent, sb.toString(), "Anhänge speichern", type);
    }

    private static ProgressIndicator createIndicator(Component parent) {
        Window w = parent == null ? null : (parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent));
        if (w instanceof JDialog) {
            return new ProgressIndicator((JDialog) w, true);
        }
        if (w instanceof JFrame) {
            return new ProgressIndicator((JFrame) w, true);
        }
        return new ProgressIndicator(EditorsRegistry.getInstance().getMainWindow(), true);
    }

    private static JCheckBox createOpenFolderCheckBox() {
        JCheckBox chk = new JCheckBox("Ordner nach dem Speichern öffnen");
        chk.setSelected(Boolean.parseBoolean(ClientSettings.getInstance().getConfiguration(ClientSettings.CONF_ATTACHMENTS_OPENFOLDERAFTERSAVE, "false")));
        return chk;
    }

    private static JPanel wrapAccessory(JCheckBox chk) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        p.add(chk, BorderLayout.SOUTH);
        return p;
    }

    private static boolean rememberOpenFolder(JCheckBox chk) {
        boolean open = chk.isSelected();
        ClientSettings.getInstance().setConfiguration(ClientSettings.CONF_ATTACHMENTS_OPENFOLDERAFTERSAVE, Boolean.toString(open));
        return open;
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String key(String fileName) {
        // case-insensitive, file systems on Windows and macOS do not distinguish case
        return fileName.toLowerCase(Locale.ROOT);
    }

    /**
     * Turns an attachment name into a name that is valid on common local file systems. Only
     * characters that are actually invalid are replaced, umlauts and spaces are kept.
     *
     * @param name attachment name
     * @return file name without path separators and reserved characters
     */
    static String toLocalFileName(String name) {
        if (name == null) {
            name = "";
        }
        StringBuilder sb = new StringBuilder(name.length());
        for (char c : name.toCharArray()) {
            if (c < 32 || "\\/:*?\"<>|".indexOf(c) >= 0) {
                sb.append('_');
            } else {
                sb.append(c);
            }
        }
        String result = sb.toString().trim();
        // Windows does not allow trailing dots or spaces
        while (result.endsWith(".") || result.endsWith(" ")) {
            result = result.substring(0, result.length() - 1);
        }
        if (result.isEmpty()) {
            result = "Anhang";
        }
        return result;
    }

    /**
     * Returns the first name of the form "base (n).ext" (n = 1, 2, ...) that is not taken.
     *
     * @param fileName original file name
     * @param taken returns true if a candidate name is already in use
     * @return a free file name
     */
    static String nextFreeName(String fileName, Predicate<String> taken) {
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot > 0 ? fileName.substring(dot) : "";
        int n = 1;
        String candidate;
        do {
            candidate = base + " (" + n + ")" + ext;
            n++;
        } while (taken.test(candidate));
        return candidate;
    }
}
