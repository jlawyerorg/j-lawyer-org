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
package org.jlawyer.reporting;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Assert;
import org.junit.Test;

/**
 * Tests the report catalog and the resolution of report privileges.
 *
 * @author jens
 */
public class ReportCatalogTest {

    @Test
    public void everyReportIdHasCatalogEntry() throws Exception {
        for (Field f : Reports.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && f.getType() == String.class && f.getName().startsWith("RPT_")) {
                String id = (String) f.get(null);
                Assert.assertNotNull("kein Katalogeintrag fuer " + id, ReportCatalog.findById(id));
            }
        }
    }

    @Test
    public void reportIdsAreUnique() {
        Set<String> ids = new HashSet<>();
        for (ReportMetadata m : ReportCatalog.getAllReports()) {
            Assert.assertTrue("doppelte Report-ID " + m.getReportId(), ids.add(m.getReportId()));
        }
    }

    @Test
    public void defaultPrivilegesAreUnchanged() {
        // the privileges that were hard-coded in ReportService before they became configurable
        Map<String, Integer> expected = new HashMap<>();
        int common = ReportMetadata.SECURITY_COMMON;
        int confidential = ReportMetadata.SECURITY_CONFIDENTIAL;
        expected.put(Reports.RPT_CASES_BYMONTH, confidential);
        expected.put(Reports.RPT_CASES_BYYEAR, common);
        expected.put(Reports.RPT_INV_ALL, common);
        expected.put(Reports.RPT_INV_OPEN, common);
        expected.put(Reports.RPT_INV_DRAFTS, common);
        expected.put(Reports.RPT_INV_OVERDUE, common);
        expected.put(Reports.RPT_PAY_ALL, common);
        expected.put(Reports.RPT_TSHEETS_OPEN_OVERVIEW, common);
        expected.put(Reports.RPT_TSHEETS_OPEN_POSITIONS, common);
        expected.put(Reports.RPT_TSHEETS_VALUES, confidential);
        expected.put(Reports.RPT_TSHEETS_VALUES_USER, common);
        expected.put(Reports.RPT_TSHEETS_VALUES_USER_TODAY, common);
        expected.put(Reports.RPT_EMPLOYEE_ACTIVITY, confidential);
        expected.put(Reports.RPT_CASES_BYSIZE, common);
        expected.put(Reports.RPT_CASES_UNSECURED, common);
        expected.put(Reports.RPT_CASES_WITHOUT_INVOICE, common);
        expected.put(Reports.RPT_REVENUE_BYCUSTOMER, confidential);
        expected.put(Reports.RPT_ACCOUNTS_ESCROW, common);
        expected.put(Reports.RPT_ACCOUNTS_EARNINGS, confidential);
        expected.put(Reports.RPT_ACCOUNTS_BOOKINGS, confidential);
        expected.put(Reports.RPT_MY_INVOICES_ALL, common);
        expected.put(Reports.RPT_MY_INVOICES_OPEN, common);
        expected.put(Reports.RPT_MY_ACCOUNTS_EARNINGS, common);
        expected.put(Reports.RPT_MY_CASES, common);
        for (Map.Entry<String, Integer> e : expected.entrySet()) {
            Assert.assertEquals(e.getKey(), (int) e.getValue(), ReportCatalog.findById(e.getKey()).getSecurityType());
        }
        Assert.assertEquals(expected.size(), ReportCatalog.getAllReports().size());
    }

    @Test
    public void unknownReportIsNotFound() {
        Assert.assertNull(ReportCatalog.findById("does.not.exist"));
        Assert.assertNull(ReportCatalog.findById(null));
    }

    @Test
    public void missingOrInvalidOverrideKeepsDefault() {
        Assert.assertEquals(ReportMetadata.SECURITY_COMMON, ReportCatalog.resolveSecurityType(ReportMetadata.SECURITY_COMMON, null));
        Assert.assertEquals(ReportMetadata.SECURITY_CONFIDENTIAL, ReportCatalog.resolveSecurityType(ReportMetadata.SECURITY_CONFIDENTIAL, ""));
        Assert.assertEquals(ReportMetadata.SECURITY_CONFIDENTIAL, ReportCatalog.resolveSecurityType(ReportMetadata.SECURITY_CONFIDENTIAL, "public"));
    }

    @Test
    public void overrideIsApplied() {
        Assert.assertEquals(ReportMetadata.SECURITY_CONFIDENTIAL, ReportCatalog.resolveSecurityType(ReportMetadata.SECURITY_COMMON, "confidential"));
        Assert.assertEquals(ReportMetadata.SECURITY_COMMON, ReportCatalog.resolveSecurityType(ReportMetadata.SECURITY_CONFIDENTIAL, " Common "));
    }

    @Test
    public void privilegeValueRoundTrip() {
        Assert.assertEquals(ReportMetadata.SECURITY_COMMON, ReportCatalog.resolveSecurityType(ReportMetadata.SECURITY_CONFIDENTIAL, ReportCatalog.toPrivilegeValue(ReportMetadata.SECURITY_COMMON)));
        Assert.assertEquals(ReportMetadata.SECURITY_CONFIDENTIAL, ReportCatalog.resolveSecurityType(ReportMetadata.SECURITY_COMMON, ReportCatalog.toPrivilegeValue(ReportMetadata.SECURITY_CONFIDENTIAL)));
    }

    @Test
    public void copyIsIndependent() {
        ReportMetadata original = ReportCatalog.findById(Reports.RPT_TSHEETS_VALUES_USER_TODAY);
        ReportMetadata copy = new ReportMetadata(original);
        copy.setSecurityType(ReportMetadata.SECURITY_CONFIDENTIAL);
        Assert.assertEquals(ReportMetadata.SECURITY_COMMON, original.getSecurityType());
        Assert.assertTrue(copy.isSingleDay());
        Assert.assertEquals(original.getName(), copy.getName());
    }
}
