/*
 *                     GNU AFFERO GENERAL PUBLIC LICENSE
 *                        Version 3, 19 November 2007
 *
 *  Copyright (C) 2007 Free Software Foundation, Inc. <https://fsf.org/>
 *  Everyone is permitted to copy and distribute verbatim copies
 *  of this license document, but changing it is not allowed.
 */
package com.jdimension.jlawyer.client.desktop;

import com.jdimension.jlawyer.client.modulebar.BadgeIcon;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.jlawyer.themes.ServerColorTheme;
import com.jdimension.jlawyer.client.ui.theme.GlassCardPanel;
import com.jdimension.jlawyer.client.ui.theme.EditorStyle;
import com.jdimension.jlawyer.client.ui.theme.GlassRowPanel;
import com.jdimension.jlawyer.client.ui.theme.UiColors;
import com.jdimension.jlawyer.client.ui.theme.UiFonts;

/**
 * Desktop panel displaying open invoice statistics as badge cards.
 * Shows two categories: invoices not yet due (green) and overdue invoices (red),
 * each with count and total amount. Used for both the "Offene Rechnungen" widget (gross totals)
 * and the "Ausstehende Rechnungsbeträge" widget (amounts still outstanding after payments).
 *
 * @author jens
 */
public class InvoicesOpenPanel extends GlassCardPanel {

    private final JLabel lblNotDueBadge;
    private final JLabel lblNotDueAmount;
    private final JLabel lblOverdueBadge;
    private final JLabel lblOverdueAmount;
    private final JLabel lblLoading;
    private final JPanel pnlCards;
    private final GlassRowPanel cardNotDue;
    private final GlassRowPanel cardOverdue;
    private final JButton cmdRefresh;

    private final NumberFormat currencyFormat;
    private final String amountPrefix;
    private volatile boolean loaded = false;

    public InvoicesOpenPanel() {
        this("Offene Rechnungen", "Rechnungen werden geladen...", "Summe: ");
    }

    /**
     * @param title title shown in the card header
     * @param loadingText placeholder shown until the first data has been loaded
     * @param amountPrefix text in front of the amounts, e.g. "Summe: "
     */
    public InvoicesOpenPanel(String title, String loadingText, String amountPrefix) {
        super();
        this.amountPrefix = amountPrefix;
        setLayout(new BorderLayout(0, 10));
        setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));

        currencyFormat = NumberFormat.getCurrencyInstance(Locale.GERMANY);

        // Header
        JPanel pnlHeader = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        pnlHeader.setOpaque(false);

        cmdRefresh = new JButton();
        cmdRefresh.setIcon(new javax.swing.ImageIcon(getClass().getResource("/icons16/material/baseline_refresh_white_36dp.png")));
        cmdRefresh.setToolTipText("Aktualisieren");
        EditorStyle.styleCardHeaderButtons(cmdRefresh);
        pnlHeader.add(cmdRefresh);
        pnlHeader.add(Box.createHorizontalStrut(6));

        JLabel lblTitle = new JLabel(title);
        EditorStyle.styleCardTitle(lblTitle);
        pnlHeader.add(lblTitle);

        add(pnlHeader, BorderLayout.NORTH);

        // Content area
        pnlCards = new JPanel();
        pnlCards.setOpaque(false);
        pnlCards.setLayout(new BoxLayout(pnlCards, BoxLayout.Y_AXIS));

        // Loading placeholder
        lblLoading = new JLabel(loadingText);
        lblLoading.setForeground(Color.WHITE);
        pnlCards.add(lblLoading);

        // Badge font
        Font badgeFont = lblLoading.getFont().deriveFont(Font.BOLD, 13f);

        // Card: Not yet due
        cardNotDue = createCard(ServerColorTheme.COLOR_LOGO_GREEN);
        lblNotDueBadge = new JLabel("0");
        lblNotDueBadge.setIcon(new BadgeIcon("0", ServerColorTheme.COLOR_LOGO_GREEN, badgeFont));
        lblNotDueBadge.setText("Noch nicht fällig");
        lblNotDueBadge.setFont(lblNotDueBadge.getFont().deriveFont(Font.BOLD, lblNotDueBadge.getFont().getSize() + 1f));
        lblNotDueBadge.setForeground(Color.WHITE);
        lblNotDueBadge.setIconTextGap(10);

        lblNotDueAmount = new JLabel(currencyFormat.format(0));
        lblNotDueAmount.setForeground(UiColors.TEXT_ON_GLASS);
        lblNotDueAmount.setFont(UiFonts.exo2Bold(18f));

        cardNotDue.add(lblNotDueBadge, createGbc(0));
        cardNotDue.add(Box.createRigidArea(new Dimension(0, 4)), createGbc(1));
        cardNotDue.add(lblNotDueAmount, createGbc(2));
        cardNotDue.setVisible(false);

        // Card: Overdue
        cardOverdue = createCard(ServerColorTheme.COLOR_LOGO_RED);
        lblOverdueBadge = new JLabel("0");
        lblOverdueBadge.setIcon(new BadgeIcon("0", ServerColorTheme.COLOR_LOGO_RED, badgeFont));
        lblOverdueBadge.setText("Fällig / Überfällig");
        lblOverdueBadge.setFont(lblOverdueBadge.getFont().deriveFont(Font.BOLD, lblOverdueBadge.getFont().getSize() + 1f));
        lblOverdueBadge.setForeground(Color.WHITE);
        lblOverdueBadge.setIconTextGap(10);

        lblOverdueAmount = new JLabel(currencyFormat.format(0));
        lblOverdueAmount.setForeground(UiColors.TEXT_ON_GLASS);
        lblOverdueAmount.setFont(UiFonts.exo2Bold(18f));

        cardOverdue.add(lblOverdueBadge, createGbc(0));
        cardOverdue.add(Box.createRigidArea(new Dimension(0, 4)), createGbc(1));
        cardOverdue.add(lblOverdueAmount, createGbc(2));
        cardOverdue.setVisible(false);

        pnlCards.add(cardNotDue);
        pnlCards.add(Box.createRigidArea(new Dimension(0, 8)));
        pnlCards.add(cardOverdue);

        add(pnlCards, BorderLayout.CENTER);
    }

    /**
     * @param accent colour of the bar on the left edge - green for invoices not yet due, red for
     * overdue ones
     */
    private GlassRowPanel createCard(Color accent) {
        GlassRowPanel card = new GlassRowPanel();
        card.setLayout(new GridBagLayout());
        card.setAccent(accent);
        card.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 16));
        Dimension maxSize = new Dimension(Integer.MAX_VALUE, 90);
        card.setMaximumSize(maxSize);
        return card;
    }

    private GridBagConstraints createGbc(int row) {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        gbc.insets = new Insets(0, 0, 0, 0);
        return gbc;
    }

    /**
     * Updates the panel with fresh invoice data.
     *
     * @param notDueCount number of open invoices not yet due
     * @param notDueTotal total amount of invoices not yet due
     * @param overdueCount number of overdue invoices
     * @param overdueTotal total amount of overdue invoices
     */
    public void updateData(long notDueCount, BigDecimal notDueTotal, long overdueCount, BigDecimal overdueTotal) {
        lblLoading.setVisible(false);

        Font badgeFont = lblNotDueBadge.getFont().deriveFont(Font.BOLD, 13f);

        lblNotDueBadge.setIcon(new BadgeIcon(String.valueOf(notDueCount), ServerColorTheme.COLOR_LOGO_GREEN, badgeFont));
        lblNotDueAmount.setText(amountPrefix + currencyFormat.format(notDueTotal));
        cardNotDue.setVisible(true);

        lblOverdueBadge.setIcon(new BadgeIcon(String.valueOf(overdueCount), ServerColorTheme.COLOR_LOGO_RED, badgeFont));
        lblOverdueAmount.setText(amountPrefix + currencyFormat.format(overdueTotal));
        cardOverdue.setVisible(true);
        loaded = true;

        revalidate();
        repaint();
    }

    /**
     * @return true once data has been shown, false while still showing the loading placeholder
     */
    public boolean isLoaded() {
        return loaded;
    }

    /**
     * Returns the refresh button so the parent can wire up action listeners.
     *
     * @return the refresh button
     */
    public JButton getRefreshButton() {
        return cmdRefresh;
    }
}
