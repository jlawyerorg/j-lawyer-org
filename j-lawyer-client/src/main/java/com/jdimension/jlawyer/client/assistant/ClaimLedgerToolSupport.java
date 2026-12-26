package com.jdimension.jlawyer.client.assistant;

import com.jdimension.jlawyer.persistence.ArchiveFileAddressesBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ClaimComponent;
import com.jdimension.jlawyer.persistence.ClaimLedger;
import com.jdimension.jlawyer.persistence.ClaimLedgerEntry;
import com.jdimension.jlawyer.persistence.ClaimLedgerParty;
import com.jdimension.jlawyer.persistence.ClaimPartyRole;
import com.jdimension.jlawyer.persistence.InterestRule;
import com.jdimension.jlawyer.persistence.PaymentAllocationMode;
import com.jdimension.jlawyer.pojo.ClaimLedgerTotals;
import com.jdimension.jlawyer.services.ArchiveFileServiceRemote;
import com.jdimension.jlawyer.services.ClaimLedgerServiceRemote;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import com.jdimension.jlawyer.services.claims.ClaimComponentInitialBooking;
import com.jdimension.jlawyer.services.claims.ClaimLedgerToolJson;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.log4j.Logger;
import org.json.simple.JsonObject;

/**
 * Client-side implementation of the claim ledger tools: list_claim_ledgers, get_claim_ledger,
 * create_claim_ledger, add_claim_component and book_claim_payment. The read tools behave the same
 * as the server-side ClaimLedgerTools; argument parsing and results are shared via
 * ClaimLedgerToolJson. Amounts, interest and allocations are always computed by the claim ledger
 * service.
 */
class ClaimLedgerToolSupport {

    private static final Logger log = Logger.getLogger(ClaimLedgerToolSupport.class.getName());

    String execute(String toolId, JsonObject args) throws Exception {
        try {
            switch (toolId) {
                case "list_claim_ledgers":
                    return listClaimLedgers(args);
                case "get_claim_ledger":
                    return getClaimLedger(args);
                case "create_claim_ledger":
                    return createClaimLedger(args);
                case "add_claim_component":
                    return addClaimComponent(args);
                case "book_claim_payment":
                    return bookClaimPayment(args);
                default:
                    return ClaimLedgerToolJson.error("Unbekanntes Werkzeug: " + toolId);
            }
        } catch (IllegalArgumentException iae) {
            return ClaimLedgerToolJson.error(iae.getMessage());
        }
    }

    private static ClaimLedgerServiceRemote ledgers() throws Exception {
        return ToolJsonUtils.getLocator().lookupClaimLedgerServiceRemote();
    }

    private static String required(JsonObject args, String key, String label) {
        String v = ClaimLedgerToolJson.stringArg(args, key);
        if (v == null) {
            throw new IllegalArgumentException(label + " (" + key + ") fehlt");
        }
        return v;
    }

    private String listClaimLedgers(JsonObject args) throws Exception {
        String caseId = required(args, "caseId", "Akten-ID");
        ArchiveFileBean caseBean = ToolJsonUtils.getLocator().lookupArchiveFileServiceRemote().getArchiveFile(caseId);
        if (caseBean == null) {
            return ClaimLedgerToolJson.error("Akte nicht gefunden: " + caseId);
        }
        ClaimLedgerServiceRemote svc = ledgers();
        List<ClaimLedger> list = svc.getClaimLedgers(caseId);
        Map<String, ClaimLedgerTotals> totals = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (ClaimLedger l : list) {
            counts.put(l.getId(), svc.getClaimComponents(l.getId()).size());
            try {
                totals.put(l.getId(), svc.calculateClaimLedgerTotals(l.getId(), null));
            } catch (Exception ex) {
                log.warn("Unable to compute totals of claim ledger " + l.getId(), ex);
            }
        }
        return ClaimLedgerToolJson.ledgerListJson(caseId, list, totals, counts);
    }

    private String getClaimLedger(JsonObject args) throws Exception {
        String caseId = required(args, "caseId", "Akten-ID");
        String ledgerId = ClaimLedgerToolJson.stringArg(args, "ledgerId");
        Date keyDate = ClaimLedgerToolJson.parseDay(args, "keyDate");
        ClaimLedgerServiceRemote svc = ledgers();
        ClaimLedger ledger = ClaimLedgerToolJson.selectLedger(svc.getClaimLedgers(caseId), ledgerId, caseId);
        String id = ledger.getId();
        List<ClaimComponent> components = svc.getClaimComponents(id);
        Map<String, List<InterestRule>> rules = new HashMap<>();
        for (ClaimComponent c : components) {
            rules.put(c.getId(), svc.getClaimComponentInterestRules(c.getId()));
        }
        return ClaimLedgerToolJson.ledgerJson(ledger, svc.getParties(id), components, rules,
                svc.getClaimLedgerEntries(id), svc.calculateClaimLedgerTotals(id, keyDate), keyDate);
    }

    /**
     * Resolves comma-separated contact ids to parties of the case.
     */
    private static List<ArchiveFileAddressesBean> resolveParties(List<ArchiveFileAddressesBean> caseParties, String ids, String key) {
        List<ArchiveFileAddressesBean> resolved = new ArrayList<>();
        if (ids == null) {
            return resolved;
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String id : ids.split(",")) {
            if (!id.trim().isEmpty()) {
                unique.add(id.trim());
            }
        }
        for (String id : unique) {
            ArchiveFileAddressesBean match = null;
            for (ArchiveFileAddressesBean p : caseParties) {
                if (p.getAddressKey() != null && id.equals(p.getAddressKey().getId())) {
                    match = p;
                    break;
                }
            }
            if (match == null) {
                throw new IllegalArgumentException(key + ": Kontakt " + id + " ist kein Beteiligter der Akte. Beteiligte über get_parties_for_case ermitteln.");
            }
            resolved.add(match);
        }
        return resolved;
    }

    private String createClaimLedger(JsonObject args) throws Exception {
        String caseId = required(args, "caseId", "Akten-ID");
        PaymentAllocationMode mode = ClaimLedgerToolJson.parseEnum(PaymentAllocationMode.class, args, "allocationMode");

        JLawyerServiceLocator locator = ToolJsonUtils.getLocator();
        ArchiveFileServiceRemote afs = locator.lookupArchiveFileServiceRemote();
        ArchiveFileBean caseBean = afs.getArchiveFile(caseId);
        if (caseBean == null) {
            return ClaimLedgerToolJson.error("Akte nicht gefunden: " + caseId);
        }
        if (caseBean.isArchived()) {
            return ClaimLedgerToolJson.error("Akte ist archiviert (abgelegt). Bitte die Akte zuerst reaktivieren.");
        }

        // resolve the parties first, so that an invalid contact leaves no half-done ledger behind
        List<ArchiveFileAddressesBean> caseParties = afs.getInvolvementDetailsForCase(caseId);
        List<ArchiveFileAddressesBean> creditors = resolveParties(caseParties, ClaimLedgerToolJson.stringArg(args, "creditorContactId"), "creditorContactId");
        List<ArchiveFileAddressesBean> debtors = resolveParties(caseParties, ClaimLedgerToolJson.stringArg(args, "debtorContactId"), "debtorContactId");
        for (ArchiveFileAddressesBean c : creditors) {
            for (ArchiveFileAddressesBean d : debtors) {
                if (c.getAddressKey().getId().equals(d.getAddressKey().getId())) {
                    return ClaimLedgerToolJson.error("Kontakt " + c.getAddressKey().getId() + " kann nicht zugleich Gläubiger und Schuldner sein");
                }
            }
        }

        // same defaults as a new ledger created in the case (ArchiveFilePanel)
        ClaimLedger ledger = new ClaimLedger();
        ledger.setArchiveFileKey(caseBean);
        String name = ClaimLedgerToolJson.stringArg(args, "name");
        ledger.setName(name != null ? name : "Forderungskonto in " + caseBean.getName() + " (" + caseBean.getFileNumber() + ")");
        String description = ClaimLedgerToolJson.stringArg(args, "description");
        ledger.setDescription(description != null ? description : "erstellt: " + new SimpleDateFormat("dd.MM.yyyy").format(new Date()));
        if (mode != null) {
            ledger.setAllocationMode(mode);
        }

        ClaimLedgerServiceRemote svc = locator.lookupClaimLedgerServiceRemote();
        ClaimLedger stored = svc.addClaimLedger(caseId, ledger);

        List<ClaimLedgerParty> added = new ArrayList<>();
        try {
            addParties(svc, stored.getId(), creditors, ClaimPartyRole.CREDITOR, added);
            addParties(svc, stored.getId(), debtors, ClaimPartyRole.DEBTOR, added);
        } catch (Exception ex) {
            log.error("Unable to add parties to claim ledger " + stored.getId(), ex);
            return ClaimLedgerToolJson.error("Das Forderungskonto " + stored.getId() + " wurde angelegt, aber nicht alle Beteiligten konnten übernommen werden: " + ex.getMessage());
        }
        return ClaimLedgerToolJson.createdLedgerJson(stored, added);
    }

    private static void addParties(ClaimLedgerServiceRemote svc, String ledgerId, List<ArchiveFileAddressesBean> caseParties, ClaimPartyRole role, List<ClaimLedgerParty> added) throws Exception {
        for (ArchiveFileAddressesBean caseParty : caseParties) {
            ClaimLedgerParty p = new ClaimLedgerParty();
            p.setRole(role);
            p.setContact(caseParty.getAddressKey());
            p.setCaseContact(caseParty);
            added.add(svc.addParty(ledgerId, p));
        }
    }

    private String addClaimComponent(JsonObject args) throws Exception {
        String ledgerId = required(args, "ledgerId", "ID des Forderungskontos");
        ClaimLedgerToolJson.ComponentInput input = ClaimLedgerToolJson.parseComponent(args);

        ClaimLedgerServiceRemote svc = ledgers();
        ClaimComponent stored = svc.addClaimComponent(input.getComponent(), input.getInterestRules(), ledgerId);

        // the server creates no booking for a new position - book it as the ledger dialog does
        List<ClaimLedgerEntry> initial;
        try {
            ClaimLedgerEntry entry = ClaimComponentInitialBooking.build(stored, input.getInterestRules(), stored.getLedger());
            initial = svc.addClaimLedgerEntry(entry, ledgerId);
        } catch (Exception ex) {
            log.error("Unable to create the initial booking of claim component " + stored.getId(), ex);
            return ClaimLedgerToolJson.error("Die Position " + stored.getId() + " wurde angelegt, die Erstbuchung ist aber fehlgeschlagen: " + ex.getMessage());
        }

        ClaimLedgerTotals totals = null;
        try {
            totals = svc.calculateClaimLedgerTotals(ledgerId, null);
        } catch (Exception ex) {
            log.warn("Unable to compute totals of claim ledger " + ledgerId, ex);
        }
        return ClaimLedgerToolJson.addedComponentJson(stored, svc.getClaimComponentInterestRules(stored.getId()), initial, totals);
    }

    private String bookClaimPayment(JsonObject args) throws Exception {
        String ledgerId = required(args, "ledgerId", "ID des Forderungskontos");
        BigDecimal amount = ClaimLedgerToolJson.parsePositiveAmount(args, "amount");
        Date paymentDate = ClaimLedgerToolJson.parseDay(args, "paymentDate");
        if (paymentDate == null) {
            return ClaimLedgerToolJson.error("Zahlungsdatum (paymentDate) fehlt");
        }
        String description = ClaimLedgerToolJson.stringArg(args, "description");

        ClaimLedgerServiceRemote svc = ledgers();
        List<ClaimLedgerEntry> booked = svc.bookPaymentAutomatically(ledgerId, amount, paymentDate, description);

        // the balance after the payment: today, or the payment date if it lies in the future
        Date now = new Date();
        Date totalsDate = paymentDate.after(now) ? paymentDate : now;
        ClaimLedgerTotals totals = null;
        try {
            totals = svc.calculateClaimLedgerTotals(ledgerId, totalsDate);
        } catch (Exception ex) {
            log.warn("Unable to compute totals of claim ledger " + ledgerId, ex);
        }
        return ClaimLedgerToolJson.bookedPaymentJson(amount, paymentDate, booked, totals, totalsDate);
    }
}
