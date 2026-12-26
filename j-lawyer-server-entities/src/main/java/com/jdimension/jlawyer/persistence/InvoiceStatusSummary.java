/*
 *                     GNU AFFERO GENERAL PUBLIC LICENSE
 *                        Version 3, 19 November 2007
 *
 *  Copyright (C) 2007 Free Software Foundation, Inc. <https://fsf.org/>
 *  Everyone is permitted to copy and distribute verbatim copies
 *  of this license document, but changing it is not allowed.
 */
package com.jdimension.jlawyer.persistence;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Summary of invoices for a given status, containing count, total gross amount and the amount
 * still outstanding (total gross minus payments booked against the invoices).
 * Used to transfer aggregated invoice data without loading full entity objects.
 *
 * @author jens
 */
public class InvoiceStatusSummary implements Serializable {

    private static final long serialVersionUID = 1L;

    private int status;
    private long count;
    private BigDecimal totalGross;
    private BigDecimal totalOpen;

    public InvoiceStatusSummary() {
    }

    public InvoiceStatusSummary(int status, long count, BigDecimal totalGross) {
        this.status = status;
        this.count = count;
        this.totalGross = totalGross != null ? totalGross : BigDecimal.ZERO;
        this.totalOpen = this.totalGross;
    }

    /**
     * @param status the invoice status (negative status as a marker, see InvoiceFacade)
     * @param count number of invoices
     * @param totalGross sum of the gross totals of the invoices
     * @param totalOpen sum of the amounts still outstanding (gross total minus payments, never below zero per invoice)
     */
    public InvoiceStatusSummary(int status, long count, BigDecimal totalGross, BigDecimal totalOpen) {
        this(status, count, totalGross);
        this.totalOpen = totalOpen != null ? totalOpen : BigDecimal.ZERO;
    }

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }

    public BigDecimal getTotalGross() {
        return totalGross;
    }

    public void setTotalGross(BigDecimal totalGross) {
        this.totalGross = totalGross;
    }

    /**
     * @return sum of the amounts still outstanding - equals the gross total unless the summary
     * was created taking payments into account
     */
    public BigDecimal getTotalOpen() {
        return totalOpen;
    }

    public void setTotalOpen(BigDecimal totalOpen) {
        this.totalOpen = totalOpen;
    }
}
