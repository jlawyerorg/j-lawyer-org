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
package org.jlawyer.io.rest.v8;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ClaimComponent;
import com.jdimension.jlawyer.persistence.ClaimComponentType;
import com.jdimension.jlawyer.persistence.ClaimLedger;
import com.jdimension.jlawyer.persistence.ClaimLedgerEntry;
import com.jdimension.jlawyer.persistence.InterestRule;
import com.jdimension.jlawyer.persistence.InterestType;
import com.jdimension.jlawyer.persistence.LedgerEntryType;
import com.jdimension.jlawyer.persistence.PaymentAllocation;
import com.jdimension.jlawyer.persistence.PaymentAllocationMode;
import com.jdimension.jlawyer.persistence.PaymentSplitProposal;
import com.jdimension.jlawyer.pojo.ClaimComponentBalance;
import com.jdimension.jlawyer.pojo.ClaimLedgerTotals;
import com.jdimension.jlawyer.persistence.ClaimProcessStage;
import com.jdimension.jlawyer.pojo.ClaimProcessStatus;
import com.jdimension.jlawyer.pojo.ClaimStatement;
import com.jdimension.jlawyer.pojo.ClaimStatementPosition;
import com.jdimension.jlawyer.pojo.DebtorBalance;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.jlawyer.io.rest.v8.pojo.RestfulClaimLedgerEntryV8;
import org.jlawyer.io.rest.v8.pojo.RestfulClaimLedgerTotalsV8;
import org.jlawyer.io.rest.v8.pojo.RestfulClaimLedgerV8;
import org.jlawyer.io.rest.v8.pojo.RestfulClaimPaymentSplitV8;
import org.jlawyer.io.rest.v8.pojo.RestfulClaimProcessStatusV8;
import org.jlawyer.io.rest.v8.pojo.RestfulClaimStatementV8;
import org.junit.Test;

/**
 * The claim ledger travels over REST as ids and plain values - never as the entities, whose
 * references run from a position to its ledger to its case and back.
 */
public class ClaimLedgerRestMapperTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static ClaimLedger ledger() {
        ArchiveFileBean caseFile = new ArchiveFileBean();
        caseFile.setId("case-1");
        ClaimLedger ledger = new ClaimLedger();
        ledger.setId("ledger-1");
        ledger.setName("Kaufpreis");
        ledger.setArchiveFileKey(caseFile);
        ledger.setAllocationMode(PaymentAllocationMode.LEGAL);
        return ledger;
    }

    private static ClaimComponent component(ClaimLedger ledger) {
        ClaimComponent cmp = new ClaimComponent();
        cmp.setId("cmp-1");
        cmp.setName("Rechnung 4711");
        cmp.setType(ClaimComponentType.MAIN_CLAIM);
        cmp.setLedger(ledger);
        cmp.setPrincipalAmount(new BigDecimal("1000.00"));
        return cmp;
    }

    @Test
    public void totalsReferToPositionsByIdOnly() throws Exception {
        ClaimLedger ledger = ledger();
        ClaimComponent cmp = component(ledger);

        ClaimLedgerTotals totals = new ClaimLedgerTotals();
        totals.setTotalMain(new BigDecimal("1000.00"));
        totals.setOpenClaim(new BigDecimal("1043.12"));
        ClaimComponentBalance balance = new ClaimComponentBalance(cmp);
        balance.setTotalOpenBalance(new BigDecimal("1043.12"));
        totals.addComponentBalance(balance);
        totals.addDebtorBalance(new DebtorBalance("party-1", "Erika Mustermann"));

        Date keyDate = new Date(1766448000000L);
        RestfulClaimLedgerTotalsV8 dto = ClaimLedgerRestMapper.toRest(totals, keyDate);

        assertEquals(keyDate.getTime(), dto.getKeyDate());
        assertEquals(new BigDecimal("1043.12"), dto.getOpenClaim());
        assertEquals(1, dto.getComponentBalances().size());
        assertEquals("cmp-1", dto.getComponentBalances().get(0).getComponentId());
        assertEquals("Rechnung 4711", dto.getComponentBalances().get(0).getComponentName());
        assertEquals("party-1", dto.getDebtorBalances().get(0).getPartyId());

        String json = JSON.writeValueAsString(dto);
        assertFalse("no entity may travel along", json.contains("\"ledger\""));
        assertFalse(json.contains("\"component\""));
        assertTrue(json.contains("\"componentId\":\"cmp-1\""));
    }

    @Test
    public void ledgerCarriesItsCaseAndPositionsButNotTheEntityGraph() throws Exception {
        ClaimLedger ledger = ledger();
        ClaimComponent cmp = component(ledger);
        List<ClaimComponent> components = new ArrayList<>();
        components.add(cmp);

        // the entity's own rule collection is lazy and unusable once detached - the mapper must
        // take the rules it is given and never touch it
        cmp.setInterestRules(null);
        InterestRule rule = new InterestRule();
        rule.setId("rule-1");
        rule.setComponent(cmp);
        rule.setInterestType(InterestType.BASIS_RELATED);
        rule.setBaseMargin(new BigDecimal("5.00"));
        List<InterestRule> rules = new ArrayList<>();
        rules.add(rule);
        Map<String, List<InterestRule>> rulesByComponentId = new HashMap<>();
        rulesByComponentId.put(cmp.getId(), rules);

        RestfulClaimLedgerV8 dto = ClaimLedgerRestMapper.toRest(ledger, components, rulesByComponentId, new ArrayList<>());

        assertEquals("case-1", dto.getCaseId());
        assertEquals("LEGAL", dto.getAllocationMode());
        assertNull(dto.getParentLedgerId());
        assertEquals(0L, dto.getLastStatementDate());
        assertEquals(cmp.getId(), dto.getComponents().get(0).getId());
        assertEquals("MAIN_CLAIM", dto.getComponents().get(0).getType());
        assertTrue(dto.getComponents().get(0).isInterestBearing());
        assertEquals(1, dto.getComponents().get(0).getInterestRules().size());
        assertEquals("BASIS_RELATED", dto.getComponents().get(0).getInterestRules().get(0).getInterestType());

        // the entities refer to each other in a circle; the DTO must serialise all the same
        String json = JSON.writeValueAsString(dto);
        assertFalse(json.contains("archiveFileKey"));
    }

    @Test
    public void entryNamesItsPosition() throws Exception {
        ClaimLedger ledger = ledger();
        ClaimLedgerEntry entry = new ClaimLedgerEntry();
        entry.setId("entry-1");
        entry.setLedger(ledger);
        entry.setComponent(component(ledger));
        entry.setType(LedgerEntryType.PAYMENT);
        entry.setAmount(new BigDecimal("150.00"));
        entry.setEntryDate(new Date(1766448000000L));

        RestfulClaimLedgerEntryV8 dto = ClaimLedgerRestMapper.toRest(entry);

        assertEquals("PAYMENT", dto.getType());
        assertEquals("cmp-1", dto.getComponentId());
        assertEquals(1766448000000L, dto.getEntryDate());
        assertNull(dto.getReversalOfId());
        JSON.writeValueAsString(dto);
    }

    @Test
    public void paymentSplitKeepsSurplusAndAllocations() throws Exception {
        ClaimLedger ledger = ledger();
        ClaimComponent cmp = component(ledger);

        PaymentSplitProposal proposal = new PaymentSplitProposal(ledger, new BigDecimal("150.00"), new Date(1766448000000L));
        proposal.setAllocationMode(PaymentAllocationMode.LEGAL);
        proposal.setSurplus(new BigDecimal("0.00"));
        PaymentAllocation allocation = new PaymentAllocation(cmp, new BigDecimal("150.00"));
        allocation.setInterestAllocation(true);
        proposal.addAllocation(allocation);

        RestfulClaimPaymentSplitV8 dto = ClaimLedgerRestMapper.toRest(proposal);

        assertEquals(new BigDecimal("150.00"), dto.getTotalAmount());
        assertEquals("LEGAL", dto.getAllocationMode());
        assertEquals(1, dto.getAllocations().size());
        assertEquals("cmp-1", dto.getAllocations().get(0).getComponentId());
        assertTrue(dto.getAllocations().get(0).isInterestAllocation());

        String json = JSON.writeValueAsString(dto);
        assertFalse(json.contains("\"ledger\""));
    }

    @Test
    public void statementCarriesItsSubLedgers() throws Exception {
        ClaimStatement statement = new ClaimStatement();
        statement.setLedgerId("ledger-1");
        statement.setKeyDate(new Date(1766448000000L));
        ClaimStatementPosition position = new ClaimStatementPosition();
        position.setComponentId("cmp-1");
        position.setType(ClaimComponentType.MAIN_CLAIM);
        statement.getPositions().add(position);
        ClaimLedgerTotals totals = new ClaimLedgerTotals();
        totals.setOpenClaim(new BigDecimal("500.00"));
        statement.setTotals(totals);

        ClaimStatement sub = new ClaimStatement();
        sub.setLedgerId("ledger-2");
        sub.setTotals(new ClaimLedgerTotals());
        statement.getSubLedgerStatements().add(sub);

        RestfulClaimStatementV8 dto = ClaimLedgerRestMapper.toRest(statement);

        assertEquals("MAIN_CLAIM", dto.getPositions().get(0).getType());
        assertEquals(new BigDecimal("500.00"), dto.getTotals().getOpenClaim());
        assertEquals(1766448000000L, dto.getTotals().getKeyDate());
        assertEquals(1, dto.getSubLedgerStatements().size());
        assertEquals("ledger-2", dto.getSubLedgerStatements().get(0).getLedgerId());
        JSON.writeValueAsString(dto);
    }

    @Test
    public void processStatusListsItsSteps() throws Exception {
        ClaimProcessStatus status = new ClaimProcessStatus();
        status.setCurrentStage(ClaimProcessStage.DUNNED);
        status.getSteps().add(new ClaimProcessStatus.Step(ClaimProcessStage.OPEN, true, new Date(1L), null));
        status.getSteps().add(new ClaimProcessStatus.Step(ClaimProcessStage.DUNNED, true, null, "1. Mahnung"));

        RestfulClaimProcessStatusV8 dto = ClaimLedgerRestMapper.toRest(status);

        assertEquals("DUNNED", dto.getCurrentStage());
        assertEquals(2, dto.getSteps().size());
        assertEquals(1L, dto.getSteps().get(0).getReachedOn());
        assertEquals(0L, dto.getSteps().get(1).getReachedOn());
        assertEquals(0L, dto.getNextDeadline());
        JSON.writeValueAsString(dto);
    }
}
