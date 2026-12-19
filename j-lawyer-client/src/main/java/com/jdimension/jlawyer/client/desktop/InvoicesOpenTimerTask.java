/*
 *                     GNU AFFERO GENERAL PUBLIC LICENSE
 *                        Version 3, 19 November 2007
 *
 *  Copyright (C) 2007 Free Software Foundation, Inc. <https://fsf.org/>
 *  Everyone is permitted to copy and distribute verbatim copies
 *  of this license document, but changing it is not allowed.
 */
package com.jdimension.jlawyer.client.desktop;

import com.jdimension.jlawyer.client.settings.ClientSettings;
import com.jdimension.jlawyer.persistence.Invoice;
import com.jdimension.jlawyer.persistence.InvoiceStatusSummary;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import java.math.BigDecimal;
import java.util.List;
import java.util.TimerTask;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import org.apache.log4j.Logger;

/**
 * Timer task that fetches open invoice summary data from the server and updates
 * the InvoicesOpenPanel with aggregated statistics (counts and totals) for
 * invoices not yet due and overdue invoices.
 * In "outstanding" mode, the totals are the amounts still outstanding (gross total minus payments)
 * instead of the gross totals.
 * The server is only queried while the panel is visible on the desktop.
 *
 * @author jens
 */
public class InvoicesOpenTimerTask extends TimerTask {

    private static final Logger log = Logger.getLogger(InvoicesOpenTimerTask.class.getName());

    private final InvoicesOpenPanel panel;
    private final boolean outstanding;
    private final BooleanSupplier panelVisible;
    private volatile boolean stopped = false;

    /**
     * @param panel the panel to update
     * @param outstanding true to show the amounts still outstanding, false to show gross totals
     * @param panelVisible evaluated on each run - the server is not queried while it returns false
     */
    public InvoicesOpenTimerTask(InvoicesOpenPanel panel, boolean outstanding, BooleanSupplier panelVisible) {
        this.panel = panel;
        this.outstanding = outstanding;
        this.panelVisible = panelVisible;
    }

    public void stop() {
        this.stopped = true;
    }

    @Override
    public void run() {
        if (stopped) {
            return;
        }
        if (panelVisible != null && !panelVisible.getAsBoolean()) {
            // widget is hidden - no need to query the server
            return;
        }

        try {
            ClientSettings settings = ClientSettings.getInstance();
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());

            int[] openStatus = new int[]{
                Invoice.STATUS_OPEN,
                Invoice.STATUS_OPEN_REMINDER1,
                Invoice.STATUS_OPEN_REMINDER2,
                Invoice.STATUS_OPEN_REMINDER3,
                Invoice.STATUS_OPEN_NONENFORCEABLE};
            List<InvoiceStatusSummary> summaries;
            if (outstanding) {
                summaries = locator.lookupInvoiceServiceRemote().getInvoicesOpenAmountSummaryByStatus(openStatus);
            } else {
                summaries = locator.lookupInvoiceServiceRemote().getInvoicesSummaryByStatus(openStatus);
            }

            long notDueCount = 0;
            BigDecimal notDueTotal = BigDecimal.ZERO;
            long overdueCount = 0;
            BigDecimal overdueTotal = BigDecimal.ZERO;

            for (InvoiceStatusSummary s : summaries) {
                BigDecimal amount = outstanding ? s.getTotalOpen() : s.getTotalGross();
                if (amount == null) {
                    amount = BigDecimal.ZERO;
                }
                if (s.getStatus() == Invoice.STATUS_OPEN) {
                    // Not-yet-due portion of STATUS_OPEN
                    notDueCount += s.getCount();
                    notDueTotal = notDueTotal.add(amount);
                } else {
                    // Overdue: negative STATUS_OPEN marker from server, plus REMINDER1-3, NONENFORCEABLE
                    overdueCount += s.getCount();
                    overdueTotal = overdueTotal.add(amount);
                }
            }

            final long fNotDueCount = notDueCount;
            final BigDecimal fNotDueTotal = notDueTotal;
            final long fOverdueCount = overdueCount;
            final BigDecimal fOverdueTotal = overdueTotal;

            SwingUtilities.invokeLater(() -> {
                if (!stopped) {
                    panel.updateData(fNotDueCount, fNotDueTotal, fOverdueCount, fOverdueTotal);
                }
            });

        } catch (Exception ex) {
            log.error("Error loading open invoices for desktop panel", ex);
        }
    }
}
