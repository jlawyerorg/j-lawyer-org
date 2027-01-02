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
package org.jlawyer.io.rest.v8.pojo;

import com.jdimension.jlawyer.persistence.Invoice;
import com.jdimension.jlawyer.persistence.InvoiceStatusSummary;
import java.math.BigDecimal;
import java.util.List;

/**
 * The amounts still outstanding on open invoices (gross total minus payments).
 */
public class RestfulOutstandingInvoicesV8 {

    private long notDueCount = 0;
    private BigDecimal notDueTotal = BigDecimal.ZERO;
    private long dueCount = 0;
    private BigDecimal dueTotal = BigDecimal.ZERO;

    /**
     * @param summaries the outstanding amounts by status; open invoices past their due date are
     * marked with the negative status
     * @return the REST representation
     */
    public static RestfulOutstandingInvoicesV8 fromSummaries(List<InvoiceStatusSummary> summaries) {
        RestfulOutstandingInvoicesV8 r = new RestfulOutstandingInvoicesV8();
        for (InvoiceStatusSummary s : summaries) {
            if (s.getStatus() == Invoice.STATUS_OPEN) {
                r.notDueCount += s.getCount();
                r.notDueTotal = r.notDueTotal.add(s.getTotalOpen());
            } else {
                r.dueCount += s.getCount();
                r.dueTotal = r.dueTotal.add(s.getTotalOpen());
            }
        }
        return r;
    }

    /**
     * @return number of invoices that are not due yet
     */
    public long getNotDueCount() {
        return notDueCount;
    }

    /**
     * @return amount outstanding on invoices that are not due yet
     */
    public BigDecimal getNotDueTotal() {
        return notDueTotal;
    }

    /**
     * @return number of invoices that are due, overdue or were reminded
     */
    public long getDueCount() {
        return dueCount;
    }

    /**
     * @return amount outstanding on invoices that are due, overdue or were reminded
     */
    public BigDecimal getDueTotal() {
        return dueTotal;
    }
}
