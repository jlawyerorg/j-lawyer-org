/*
 *                     GNU AFFERO GENERAL PUBLIC LICENSE
 *                        Version 3, 19 November 2007
 */
package com.jdimension.jlawyer.client.utils;

import com.jdimension.jlawyer.client.settings.ClientSettings;
import java.awt.BorderLayout;
import java.awt.Container;
import java.awt.Dimension;
import java.io.File;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JPanel;

/**
 *
 * @author jens
 */
public final class FileChooserUtils {

    private FileChooserUtils() {
    }

    public static JFileChooser createFileChooser() {
        return createFileChooser(ClientSettings.CONF_FILECHOOSER_LASTDIR);
    }

    public static JFileChooser createFileChooser(String lastDirectoryKey) {
        File startDirectory = getStartDirectory(lastDirectoryKey);
        if (startDirectory == null) {
            return new JFileChooser();
        }
        return new JFileChooser(startDirectory);
    }

    public static String getStartDirectoryPath(String lastDirectoryKey) {
        File startDirectory = getStartDirectory(lastDirectoryKey);
        if (startDirectory == null) {
            File currentDirectory = new JFileChooser().getCurrentDirectory();
            if (currentDirectory != null) {
                return currentDirectory.getAbsolutePath();
            }
            return new File(".").getAbsolutePath();
        }
        return startDirectory.getAbsolutePath();
    }

    public static void configureStartDirectory(JFileChooser chooser) {
        configureStartDirectory(chooser, ClientSettings.CONF_FILECHOOSER_LASTDIR);
    }

    public static void configureStartDirectory(JFileChooser chooser, String lastDirectoryKey) {
        File startDirectory = getStartDirectory(lastDirectoryKey);
        if (startDirectory != null) {
            chooser.setCurrentDirectory(startDirectory);
        }
    }

    public static void rememberDirectory(JFileChooser chooser) {
        rememberDirectory(ClientSettings.CONF_FILECHOOSER_LASTDIR, chooser);
    }

    public static void rememberDirectory(String lastDirectoryKey, JFileChooser chooser) {
        File directory = getSelectedDirectory(chooser);
        if (directory == null || !directory.exists() || !directory.isDirectory()) {
            return;
        }

        ClientSettings settings = ClientSettings.getInstance();
        if (lastDirectoryKey != null) {
            settings.setConfiguration(lastDirectoryKey, directory.getAbsolutePath());
        }
        if (isSharedLastDirectoryKey(lastDirectoryKey)) {
            settings.setConfiguration(ClientSettings.CONF_FILECHOOSER_LASTDIR, directory.getAbsolutePath());
        }
    }

    /**
     * Places an additional option (e.g. a checkbox) at the left end of the row that holds the
     * approve and cancel buttons. Must be called before the chooser is shown. If the look and feel
     * does not expose its button row, the option is shown as a regular chooser accessory.
     *
     * @param chooser the file chooser to extend
     * @param option the component to add
     */
    public static void addToButtonRow(JFileChooser chooser, JComponent option) {
        JButton approveButton = chooser.getUI().getDefaultButton(chooser);
        Container buttonPanel = approveButton == null ? null : approveButton.getParent();
        Container bottomPanel = buttonPanel == null ? null : buttonPanel.getParent();
        if (bottomPanel == null || !(bottomPanel.getLayout() instanceof BoxLayout)) {
            chooser.setAccessory(option);
            return;
        }

        // the buttons sit at the bottom of their panel, below a gap: same height + bottom alignment
        // puts the option on one line with them
        option.setPreferredSize(null);
        Dimension size = option.getPreferredSize();
        option.setPreferredSize(new Dimension(size.width, Math.max(size.height, approveButton.getPreferredSize().height)));
        JPanel optionPanel = new JPanel(new BorderLayout());
        optionPanel.add(option, BorderLayout.SOUTH);

        int index = bottomPanel.getComponentZOrder(buttonPanel);
        JPanel row = new JPanel(new BorderLayout());
        row.add(optionPanel, BorderLayout.WEST);
        row.add(buttonPanel, BorderLayout.CENTER);
        bottomPanel.add(row, index);
    }

    private static File getStartDirectory(String lastDirectoryKey) {
        ClientSettings settings = ClientSettings.getInstance();
        File startDirectory = getConfiguredDirectory(settings, lastDirectoryKey);
        if (startDirectory == null && isSharedLastDirectoryKey(lastDirectoryKey)) {
            startDirectory = getConfiguredDirectory(settings, ClientSettings.CONF_FILECHOOSER_LASTDIR);
        }
        if (startDirectory == null) {
            startDirectory = getFallbackDirectory();
        }
        return startDirectory;
    }

    private static File getConfiguredDirectory(ClientSettings settings, String key) {
        if (key == null) {
            return null;
        }
        String path = settings.getConfiguration(key, null);
        if (path == null || "".equals(path.trim())) {
            return null;
        }

        File directory = new File(path);
        return directory.exists() && directory.isDirectory() ? directory : null;
    }

    private static File getSelectedDirectory(JFileChooser chooser) {
        if (chooser == null) {
            return null;
        }

        File selectedFile = chooser.getSelectedFile();
        if (chooser.getFileSelectionMode() == JFileChooser.DIRECTORIES_ONLY) {
            if (selectedFile != null && selectedFile.exists() && selectedFile.isDirectory()) {
                return selectedFile;
            }
            return chooser.getCurrentDirectory();
        }
        if (selectedFile == null) {
            File[] selectedFiles = chooser.getSelectedFiles();
            if (selectedFiles != null && selectedFiles.length > 0) {
                selectedFile = selectedFiles[0];
            }
        }
        if (selectedFile == null) {
            selectedFile = chooser.getCurrentDirectory();
        }

        if (selectedFile == null) {
            return null;
        }
        return selectedFile.isDirectory() ? selectedFile : selectedFile.getParentFile();
    }

    private static boolean isSharedLastDirectoryKey(String lastDirectoryKey) {
        return lastDirectoryKey == null || ClientSettings.CONF_FILECHOOSER_LASTDIR.equals(lastDirectoryKey);
    }

    private static File getFallbackDirectory() {
        File home = new File(System.getProperty("user.home", "."));
        if (home.exists() && home.isDirectory()) {
            return home;
        }

        File currentDirectory = new File(".").getAbsoluteFile();
        return currentDirectory.exists() && currentDirectory.isDirectory() ? currentDirectory : null;
    }
}
