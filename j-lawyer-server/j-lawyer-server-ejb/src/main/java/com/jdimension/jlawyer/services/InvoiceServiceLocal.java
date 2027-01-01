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
package com.jdimension.jlawyer.services;

import com.jdimension.jlawyer.persistence.Invoice;
import com.jdimension.jlawyer.persistence.BankStatementsCSVConfig;
import com.jdimension.jlawyer.persistence.InvoicePool;
import com.jdimension.jlawyer.persistence.InvoicePositionTemplate;
import com.jdimension.jlawyer.persistence.InvoiceStatusSummary;
import com.jdimension.jlawyer.persistence.InvoiceType;
import java.math.BigDecimal;
import java.util.List;
import javax.ejb.Local;

/**
 *
 * @author jens
 */
@Local
public interface InvoiceServiceLocal {

    List<InvoicePool> getAllInvoicePools() throws Exception;
    List<InvoiceType> getAllInvoiceTypes() throws Exception;

    // Invoice pool / type administration. Already implemented for the remote interface; exposed on
    // the local interface so the configuration REST endpoints can manage this master data.
    InvoicePool addInvoicePool(InvoicePool ip);
    InvoicePool updateInvoicePool(InvoicePool ip);
    void removeInvoicePool(InvoicePool ip);
    List<String> previewInvoiceNumbering(InvoicePool testPool) throws Exception;

    InvoiceType addInvoiceType(InvoiceType invoiceType) throws Exception;
    InvoiceType updateInvoiceType(InvoiceType invoiceType) throws Exception;
    void removeInvoiceType(InvoiceType invoiceType) throws Exception;

    List<InvoicePositionTemplate> getAllInvoicePositionTemplates() throws Exception;
    InvoicePositionTemplate addInvoicePositionTemplate(InvoicePositionTemplate tpl);
    InvoicePositionTemplate updateInvoicePositionTemplate(InvoicePositionTemplate tpl);
    void removeInvoicePositionTemplate(InvoicePositionTemplate tpl);

    List<Invoice> getInvoicesByStatus(int... status) throws Exception;

    List<Invoice> getInvoicesByCreationDate(java.util.Date fromInclusive, java.util.Date toExclusive) throws Exception;

    /**
     * Searches invoices by number or name, newest first, limited to cases the caller may see.
     *
     * @param query search term
     * @return matching invoices, at most 100
     * @throws Exception if the cases of the caller can not be determined
     */
    List<Invoice> searchInvoices(String query) throws Exception;

    List<InvoiceStatusSummary> getInvoicesSummaryByStatus(int... status) throws Exception;

    List<InvoiceStatusSummary> getInvoicesOpenAmountSummaryByStatus(int... status) throws Exception;

    String nextInvoiceNumber(InvoicePool pool) throws Exception;

    void checkInvoicesDue();

    byte[] getGiroCode(String senderPrincipalId, BigDecimal amount, String purpose) throws Exception;

    List<BankStatementsCSVConfig> getAllBankStatementsCSVConfigurations() throws Exception;

    BankStatementsCSVConfig addBankStatementsCSVConfiguration(BankStatementsCSVConfig csv) throws Exception;

    BankStatementsCSVConfig updateBankStatementsCSVConfiguration(BankStatementsCSVConfig csv) throws Exception;

    void removeBankStatementsCSVConfiguration(BankStatementsCSVConfig csv) throws Exception;

}
