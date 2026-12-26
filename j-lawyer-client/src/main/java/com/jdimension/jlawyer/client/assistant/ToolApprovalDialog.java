package com.jdimension.jlawyer.client.assistant;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.ColorFunctions;
import com.jdimension.jlawyer.ai.ToolDefinition;
import com.jdimension.jlawyer.client.assistant.ToolArgumentPresenter.Kind;
import com.jdimension.jlawyer.client.assistant.ToolArgumentPresenter.PresentedArgument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.UIManager;
import javax.swing.text.View;
import org.json.simple.Jsoner;

/**
 * Modal dialog for approving or denying tool calls from the AI assistant. Shows what the tool
 * call does (summary, tool group, risk) and its arguments in a human-readable form.
 */
public class ToolApprovalDialog extends JDialog {

    private static final int DIALOG_WIDTH = 720;
    private static final int MIN_HEIGHT = 300;
    /** Width of the parameter column in pixels; longer labels wrap. */
    private static final int KEY_COLUMN_WIDTH = 190;
    /** Long texts with more characters or lines than this get their own scroll area. */
    private static final int LONG_TEXT_CHARS = 400;
    private static final int LONG_TEXT_LINES = 6;
    private static final int MAX_VALUE_CHARS = 5000;

    private static final Color RISK_LOW = new Color(76, 175, 80);
    private static final Color RISK_MEDIUM = new Color(255, 152, 0);
    private static final Color RISK_HIGH = new Color(244, 67, 54);

    private static final Map<String, String> GROUP_ICONS = new HashMap<>();

    static {
        GROUP_ICONS.put(ToolRegistry.GROUP_CORE, "/icons32/material/baseline_search_blue_36dp.png");
        GROUP_ICONS.put("documents", "/icons32/material/baseline_insert_drive_file_blue_36dp.png");
        GROUP_ICONS.put("cases_contacts", "/icons32/material/baseline_perm_contact_calendar_blue_36dp.png");
        GROUP_ICONS.put("network", "/icons16/material/baseline_share_black_48dp.png");
        GROUP_ICONS.put("calendar", "/icons32/material/baseline_event_available_blue_36dp.png");
        GROUP_ICONS.put("finance", "/icons16/material/account_balance_20dp_0E72B5_FILL0_wght400_GRAD0_opsz20.png");
        GROUP_ICONS.put("claims", "/icons16/material/payments_24dp_0E72B5.png");
        GROUP_ICONS.put("mail", "/icons32/material/baseline_email_blue_36dp.png");
        GROUP_ICONS.put("bea", "/icons32/bea32.png");
        GROUP_ICONS.put("scans", "/icons32/material/baseline_scanner_blue_36dp.png");
        GROUP_ICONS.put("research", "/icons32/material/baseline_search_blue_36dp.png");
    }

    private static final String DEFAULT_ICON = "/icons16/material/j-lawyer-ai.png";

    private String approvalResult = "deny";
    private final JPanel contentPanel;
    private final JPanel buttonPanel;

    /**
     * Creates the dialog without resolved arguments; the arguments are formatted but IDs are not
     * resolved.
     */
    public ToolApprovalDialog(JDialog parent, String toolSummary, String toolName,
            String riskLevel, ToolDefinition toolDef, String argumentsJson) {
        this(parent, toolSummary, toolName, riskLevel, toolDef, argumentsJson, ToolRegistry.getToolGroup(toolName),
                new ToolArgumentPresenter(null).present(toolDef, toolName, argumentsJson));
    }

    /**
     * @param parent owner of the modal dialog
     * @param toolSummary human-readable summary of the call (ToolRegistry.formatToolCallSummary)
     * @param toolName tool ID as called by the model
     * @param riskLevel one of the ToolDefinition.RISK_* constants
     * @param toolDef tool definition, may be null
     * @param argumentsJson raw arguments, shown under "Technische Details"
     * @param toolGroup tool group, used for the icon; may be null
     * @param arguments the arguments prepared by {@link ToolArgumentPresenter}
     */
    public ToolApprovalDialog(JDialog parent, String toolSummary, String toolName,
            String riskLevel, ToolDefinition toolDef, String argumentsJson,
            String toolGroup, List<PresentedArgument> arguments) {
        super(parent, "Werkzeugaufruf genehmigen", true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        Color panelBg = uiColor("Panel.background", new Color(242, 242, 242));
        Color borderColor = uiColor("Component.borderColor", new Color(200, 200, 200));
        Color secondaryText = uiColor("Label.disabledForeground", new Color(110, 110, 110));
        Color cardBg = uiColor("TextField.background", Color.WHITE);

        Color riskColor;
        String riskLabel;
        if (ToolDefinition.RISK_HIGH.equals(riskLevel)) {
            riskColor = RISK_HIGH;
            riskLabel = "Hohes Risiko";
        } else if (ToolDefinition.RISK_MEDIUM.equals(riskLevel)) {
            riskColor = RISK_MEDIUM;
            riskLabel = "Mittleres Risiko";
        } else {
            riskColor = RISK_LOW;
            riskLabel = "Niedriges Risiko";
        }

        // Scrollable panel so the width always tracks the viewport (shrinks back when the dialog is narrowed)
        contentPanel = new ScrollablePanel();
        contentPanel.setLayout(new BoxLayout(contentPanel, BoxLayout.Y_AXIS));
        contentPanel.setBorder(BorderFactory.createEmptyBorder(14, 14, 8, 14));

        // --- Header: accent strip, group icon, summary, risk pill ---
        RoundedPanel header = new RoundedPanel(ColorFunctions.mix(riskColor, panelBg, 0.10f),
                ColorFunctions.mix(riskColor, panelBg, 0.45f), riskColor, 12);
        header.setLayout(new BorderLayout(12, 0));
        header.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 12));
        header.setAlignmentX(Component.LEFT_ALIGNMENT);

        ImageIcon groupIcon = loadIcon(toolGroup);
        if (groupIcon != null) {
            JLabel iconLabel = new JLabel(groupIcon);
            iconLabel.setVerticalAlignment(JLabel.TOP);
            header.add(iconLabel, BorderLayout.WEST);
        }

        JPanel headerText = new JPanel();
        headerText.setOpaque(false);
        headerText.setLayout(new BoxLayout(headerText, BoxLayout.Y_AXIS));
        JLabel intro = new JLabel("Ingo m\u00f6chte ein Werkzeug verwenden");
        intro.setForeground(secondaryText);
        intro.setFont(intro.getFont().deriveFont(intro.getFont().getSize2D() - 1f));
        intro.setAlignmentX(Component.LEFT_ALIGNMENT);
        headerText.add(intro);
        headerText.add(Box.createVerticalStrut(3));
        String summary = (toolSummary != null && !toolSummary.trim().isEmpty()) ? toolSummary : toolName;
        JTextArea summaryArea = wrappingText(summary);
        summaryArea.setFont(summaryArea.getFont().deriveFont(Font.BOLD, summaryArea.getFont().getSize2D() + 3f));
        summaryArea.setAlignmentX(Component.LEFT_ALIGNMENT);
        headerText.add(summaryArea);
        header.add(headerText, BorderLayout.CENTER);

        JPanel pillHolder = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        pillHolder.setOpaque(false);
        pillHolder.add(new PillLabel("\u25CF " + riskLabel, riskColor, ColorFunctions.mix(riskColor, panelBg, 0.18f)));
        header.add(pillHolder, BorderLayout.EAST);

        header.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        contentPanel.add(header);
        contentPanel.add(Box.createVerticalStrut(12));

        // --- Parameters ---
        if (arguments != null && !arguments.isEmpty()) {
            JPanel params = buildParametersPanel(arguments, cardBg, borderColor, secondaryText);
            params.setAlignmentX(Component.LEFT_ALIGNMENT);
            contentPanel.add(params);
            contentPanel.add(Box.createVerticalStrut(10));
        } else {
            JLabel none = new JLabel("Keine Parameter");
            none.setForeground(secondaryText);
            none.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));
            none.setAlignmentX(Component.LEFT_ALIGNMENT);
            contentPanel.add(none);
            contentPanel.add(Box.createVerticalStrut(10));
        }

        // --- What does the tool do? (collapsed) ---
        if (toolDef != null && toolDef.getDescription() != null && !toolDef.getDescription().trim().isEmpty()) {
            JTextArea descArea = wrappingText(toolDef.getDescription().trim());
            descArea.setForeground(secondaryText);
            descArea.setBorder(BorderFactory.createEmptyBorder(4, 18, 4, 4));
            contentPanel.add(collapsible("Was macht dieses Werkzeug?", descArea));
            contentPanel.add(Box.createVerticalStrut(4));
        }

        // --- Technical details (collapsed) ---
        StringBuilder tech = new StringBuilder("Werkzeug: ").append(toolName);
        if (argumentsJson != null && !argumentsJson.trim().isEmpty()) {
            String pretty;
            try {
                pretty = Jsoner.prettyPrint(argumentsJson);
            } catch (Exception ex) {
                pretty = argumentsJson;
            }
            tech.append("\n\n").append(pretty);
        }
        JTextArea techArea = new JTextArea(tech.toString());
        techArea.setEditable(false);
        techArea.setLineWrap(true);
        techArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, techArea.getFont().getSize() - 1));
        techArea.setBackground(cardBg);
        techArea.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        JScrollPane techScroll = new JScrollPane(techArea);
        techScroll.setBorder(BorderFactory.createLineBorder(borderColor));
        techScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        techScroll.setPreferredSize(new Dimension(100, 160));
        JPanel techHolder = new JPanel(new BorderLayout());
        techHolder.setOpaque(false);
        techHolder.setBorder(BorderFactory.createEmptyBorder(4, 18, 4, 4));
        techHolder.add(techScroll, BorderLayout.CENTER);
        contentPanel.add(collapsible("Technische Details", techHolder));

        JScrollPane scrollPane = new JScrollPane(contentPanel);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        getContentPane().add(scrollPane, BorderLayout.CENTER);

        // --- Buttons (outside the scroll pane, fixed at the bottom) ---
        buttonPanel = new JPanel(new BorderLayout());
        buttonPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, borderColor),
                BorderFactory.createEmptyBorder(8, 14, 8, 10)));

        JLabel hint = new JLabel("\u21B5 Erlauben  \u00b7  Esc Ablehnen");
        hint.setForeground(secondaryText);
        hint.setFont(hint.getFont().deriveFont(hint.getFont().getSize2D() - 1f));
        buttonPanel.add(hint, BorderLayout.WEST);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));

        JButton btnDeny = new JButton("Ablehnen");
        btnDeny.addActionListener(e -> close("deny"));

        JButton btnAllow = new JButton("Erlauben");
        btnAllow.addActionListener(e -> close("allow"));

        JPopupMenu moreMenu = new JPopupMenu();
        JMenuItem itemSession = new JMenuItem("F\u00fcr Sitzung erlauben");
        itemSession.setToolTipText("Dieses Werkzeug bis zum Ende der Sitzung ohne Nachfrage ausf\u00fchren");
        itemSession.addActionListener(e -> close("session"));
        JMenuItem itemAlways = new JMenuItem("Immer erlauben");
        itemAlways.setToolTipText("Dieses Werkzeug k\u00fcnftig immer ohne Nachfrage ausf\u00fchren");
        itemAlways.addActionListener(e -> close("always"));
        moreMenu.add(itemSession);
        moreMenu.add(itemAlways);

        JButton btnMore = new JButton("\u25BE");
        btnMore.setToolTipText("Weitere Freigabeoptionen");
        btnMore.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_ROUND_RECT);
        btnMore.addActionListener(e -> moreMenu.show(btnMore, 0, btnMore.getHeight()));

        buttons.add(btnDeny);
        buttons.add(Box.createHorizontalStrut(6));
        buttons.add(btnAllow);
        buttons.add(btnMore);
        buttonPanel.add(buttons, BorderLayout.EAST);
        getContentPane().add(buttonPanel, BorderLayout.SOUTH);

        // Default button and key bindings
        getRootPane().setDefaultButton(btnAllow);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "deny");
        getRootPane().getActionMap().put("deny", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                close("deny");
            }
        });

        fitToContent();
        setLocationRelativeTo(parent);
        btnAllow.requestFocusInWindow();
    }

    private void close(String result) {
        approvalResult = result;
        dispose();
    }

    /**
     * Fixed width; the height follows the content but stays between MIN_HEIGHT and the screen height.
     */
    private void fitToContent() {
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        int width = Math.min(DIALOG_WIDTH, screen.width - 40);
        // Wrapped texts know their height only once they have a width: lay out at the target width,
        // invalidate the whole tree (a second validate() alone is a no-op on a valid tree) and lay out again.
        setSize(width, 700);
        validate();
        invalidateTree(getContentPane());
        validate();
        Insets insets = getInsets();
        int height = contentPanel.getPreferredSize().height + buttonPanel.getPreferredSize().height
                + insets.top + insets.bottom + 8;
        setSize(width, Math.max(MIN_HEIGHT, Math.min(height, screen.height - 80)));
        validate();
    }

    private static void invalidateTree(Component c) {
        c.invalidate();
        if (c instanceof java.awt.Container) {
            for (Component child : ((java.awt.Container) c).getComponents()) {
                invalidateTree(child);
            }
        }
    }

    private JPanel buildParametersPanel(List<PresentedArgument> arguments, Color cardBg, Color borderColor, Color secondaryText) {
        RoundedPanel table = new RoundedPanel(cardBg, borderColor, null, 10);
        table.setLayout(new GridBagLayout());
        table.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));

        GridBagConstraints gc = new GridBagConstraints();
        gc.gridy = 0;
        gc.anchor = GridBagConstraints.NORTHWEST;

        boolean first = true;
        for (PresentedArgument arg : arguments) {
            if (!first) {
                gc.gridx = 0;
                gc.gridwidth = 2;
                gc.weightx = 1.0;
                gc.fill = GridBagConstraints.HORIZONTAL;
                gc.insets = new Insets(0, 0, 0, 0);
                JSeparator sep = new JSeparator();
                sep.setForeground(ColorFunctions.mix(borderColor, cardBg, 0.6f));
                table.add(sep, gc);
                gc.gridy++;
            }
            first = false;
            gc.gridwidth = 1;
            String tooltip = toHtmlTooltip(arg.getTooltip());

            // label column: fixed width, longer labels wrap
            gc.gridx = 0;
            gc.weightx = 0;
            gc.fill = GridBagConstraints.NONE;
            gc.insets = new Insets(6, 0, 6, 14);
            JLabel key = new JLabel("<html><div style='width:" + KEY_COLUMN_WIDTH + "px'>"
                    + escapeHtml(arg.getLabel()) + "</div></html>");
            key.setForeground(secondaryText);
            key.setToolTipText(tooltip);
            table.add(key, gc);

            // value column
            gc.gridx = 1;
            gc.weightx = 1.0;
            gc.fill = GridBagConstraints.HORIZONTAL;
            gc.insets = new Insets(6, 0, 6, 0);
            String value = arg.getValue();
            if (value.length() > MAX_VALUE_CHARS) {
                value = value.substring(0, MAX_VALUE_CHARS) + "\u2026";
            }
            JTextArea valArea = wrappingText(value);
            valArea.setToolTipText(tooltip);
            if (arg.getKind() == Kind.LONGTEXT && isLong(value)) {
                valArea.setRows(LONG_TEXT_LINES);
                valArea.setCaretPosition(0);
                JScrollPane sp = new JScrollPane(valArea);
                sp.setBorder(BorderFactory.createEmptyBorder());
                sp.setOpaque(false);
                sp.getViewport().setOpaque(false);
                sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
                table.add(sp, gc);
            } else {
                table.add(valArea, gc);
            }
            gc.gridy++;
        }
        return table;
    }

    private static boolean isLong(String value) {
        return value.length() > LONG_TEXT_CHARS || value.split("\n", -1).length > LONG_TEXT_LINES;
    }

    /**
     * A section with a clickable title that shows or hides its content; collapsed initially.
     */
    private JPanel collapsible(String title, JComponent content) {
        JPanel section = new JPanel(new BorderLayout());
        section.setOpaque(false);
        section.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel toggle = new JLabel("\u25B8  " + title);
        toggle.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        toggle.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        Color link = UIManager.getColor("Component.linkColor");
        if (link != null) {
            toggle.setForeground(link);
        }
        content.setVisible(false);
        toggle.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                boolean show = !content.isVisible();
                content.setVisible(show);
                toggle.setText((show ? "\u25BE  " : "\u25B8  ") + title);
                Point keep = getLocation();
                fitToContent();
                setLocation(keep);
            }
        });
        section.add(toggle, BorderLayout.NORTH);
        section.add(content, BorderLayout.CENTER);
        section.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        return section;
    }

    private static JTextArea wrappingText(String text) {
        JTextArea area = new WrappingTextArea(text);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setEditable(false);
        area.setOpaque(false);
        area.setBorder(null);
        area.setFocusable(false);
        return area;
    }

    private static ImageIcon loadIcon(String toolGroup) {
        String path = toolGroup == null ? null : GROUP_ICONS.get(toolGroup);
        if (path == null) {
            path = DEFAULT_ICON;
        }
        URL url = ToolApprovalDialog.class.getResource(path);
        if (url == null) {
            return null;
        }
        ImageIcon icon = new ImageIcon(url);
        if (icon.getIconWidth() <= 0) {
            return null;
        }
        return new ImageIcon(icon.getImage().getScaledInstance(28, 28, Image.SCALE_SMOOTH));
    }

    private static Color uiColor(String key, Color fallback) {
        Color c = UIManager.getColor(key);
        return c != null ? c : fallback;
    }

    private static String toHtmlTooltip(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        return "<html><div style='width:360px'>" + escapeHtml(text).replace("\n", "<br>") + "</div></html>";
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    public String getApprovalResult() {
        return approvalResult;
    }

    /**
     * Panel with a rounded background, an optional rounded border and an optional accent strip on
     * the left.
     */
    private static class RoundedPanel extends JPanel {

        private final Color fill;
        private final Color border;
        private final Color accent;
        private final int arc;

        RoundedPanel(Color fill, Color border, Color accent, int arc) {
            this.fill = fill;
            this.border = border;
            this.accent = accent;
            this.arc = arc;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                g2.setColor(fill);
                g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
                if (accent != null) {
                    g2.setClip(0, 0, 6, h);
                    g2.setColor(accent);
                    g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
                    g2.setClip(null);
                }
                if (border != null) {
                    g2.setColor(border);
                    g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                }
            } finally {
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    /** Small label on a rounded, tinted background. */
    private static class PillLabel extends JLabel {

        private final Color fill;

        PillLabel(String text, Color foreground, Color fill) {
            super(text);
            this.fill = fill;
            setForeground(foreground);
            setFont(getFont().deriveFont(Font.BOLD, getFont().getSize2D() - 1f));
            setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(fill);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
            } finally {
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    /**
     * Text area whose preferred height is the wrapped height at its current width (or a default
     * width before the first layout), and whose preferred width is small, so layouts stretch it
     * instead of reserving the width of the longest unwrapped line.
     */
    private static class WrappingTextArea extends JTextArea {

        private static final int DEFAULT_WIDTH = 400;
        private static final int MIN_PREFERRED_WIDTH = 50;

        WrappingTextArea(String text) {
            super(text);
        }

        @Override
        public Dimension getPreferredSize() {
            if (isPreferredSizeSet() || getUI() == null) {
                return super.getPreferredSize();
            }
            Insets in = getInsets();
            int width = getWidth() > 0 ? getWidth() : DEFAULT_WIDTH;
            View root = getUI().getRootView(this);
            root.setSize(Math.max(1, width - in.left - in.right), Integer.MAX_VALUE);
            int height = (int) Math.ceil(root.getPreferredSpan(View.Y_AXIS)) + in.top + in.bottom;
            return new Dimension(MIN_PREFERRED_WIDTH, height);
        }
    }

    /**
     * A JPanel that implements Scrollable to track the viewport width, preventing the panel from
     * staying wider than the scroll pane after resizing.
     */
    private static class ScrollablePanel extends JPanel implements Scrollable {

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle visibleRect, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle visibleRect, int orientation, int direction) {
            return visibleRect.height;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
