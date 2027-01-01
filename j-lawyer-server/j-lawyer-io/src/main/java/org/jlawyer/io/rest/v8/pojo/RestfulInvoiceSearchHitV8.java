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

import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.Invoice;
import java.math.BigDecimal;

/** An invoice found by the global search, with the case it belongs to. */
public class RestfulInvoiceSearchHitV8 {

    private String id;
    private String invoiceNumber;
    private String name;
    /** Display name of the invoice type. */
    private String type;
    /** Status label as used by the other invoice endpoints, e.g. "offen". */
    private String status;
    /** Creation date as epoch milliseconds (UTC). */
    private Long created;
    private BigDecimal totalGross;
    private String currency;
    private String caseId;
    private String caseFileNumber;
    private String caseName;

    public static RestfulInvoiceSearchHitV8 fromInvoice(Invoice inv) {
        RestfulInvoiceSearchHitV8 h = new RestfulInvoiceSearchHitV8();
        h.id = inv.getId();
        h.invoiceNumber = inv.getInvoiceNumber();
        h.name = inv.getName();
        h.type = inv.getInvoiceType() == null ? null : inv.getInvoiceType().getDisplayName();
        h.status = inv.getStatusString();
        h.created = inv.getCreationDate() == null ? null : inv.getCreationDate().getTime();
        h.totalGross = inv.getTotalGross();
        h.currency = inv.getCurrency();
        ArchiveFileBean afb = inv.getArchiveFileKey();
        if (afb != null) {
            h.caseId = afb.getId();
            h.caseFileNumber = afb.getFileNumber();
            h.caseName = afb.getName();
        }
        return h;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public void setInvoiceNumber(String invoiceNumber) {
        this.invoiceNumber = invoiceNumber;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getCreated() {
        return created;
    }

    public void setCreated(Long created) {
        this.created = created;
    }

    public BigDecimal getTotalGross() {
        return totalGross;
    }

    public void setTotalGross(BigDecimal totalGross) {
        this.totalGross = totalGross;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getCaseId() {
        return caseId;
    }

    public void setCaseId(String caseId) {
        this.caseId = caseId;
    }

    public String getCaseFileNumber() {
        return caseFileNumber;
    }

    public void setCaseFileNumber(String caseFileNumber) {
        this.caseFileNumber = caseFileNumber;
    }

    public String getCaseName() {
        return caseName;
    }

    public void setCaseName(String caseName) {
        this.caseName = caseName;
    }
}
