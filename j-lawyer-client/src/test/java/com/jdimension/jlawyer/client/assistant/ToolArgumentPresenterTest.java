package com.jdimension.jlawyer.client.assistant;

import com.jdimension.jlawyer.ai.ToolDefinition;
import com.jdimension.jlawyer.ai.ToolParameter;
import com.jdimension.jlawyer.client.assistant.ToolArgumentPresenter.Kind;
import com.jdimension.jlawyer.client.assistant.ToolArgumentPresenter.PresentedArgument;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Tests how the approval dialog presents tool arguments: labels, formatting, ordering and ID
 * resolution with an in-memory resolver.
 */
public class ToolArgumentPresenterTest {

    private static final ToolArgumentPresenter.IdResolver RESOLVER = new ToolArgumentPresenter.IdResolver() {
        @Override
        public String resolveCase(String id) {
            return "c1".equals(id) ? "123/26 \u00b7 M\u00fcller ./. Schmidt" : null;
        }

        @Override
        public String resolveContact(String id) {
            if ("k1".equals(id)) {
                return "Max Mustermann";
            }
            if ("boom".equals(id)) {
                throw new IllegalStateException("no access");
            }
            return null;
        }

        @Override
        public String resolveDocument(String id) {
            return "d1".equals(id) ? "Vollmacht.pdf" : null;
        }
    };

    private static PresentedArgument find(List<PresentedArgument> rows, String name) {
        for (PresentedArgument r : rows) {
            if (r.getName().equals(name)) {
                return r;
            }
        }
        fail("no row for " + name);
        return null;
    }

    @Test
    public void testDates() {
        assertEquals("01.04.2026", ToolArgumentPresenter.formatDate("2026-04-01"));
        assertEquals("01.03.2025 09:30", ToolArgumentPresenter.formatDate("2025-03-01T09:30:00"));
        assertEquals("01.03.2025 09:30", ToolArgumentPresenter.formatDate("2025-03-01 09:30"));
        assertEquals("morgen", ToolArgumentPresenter.formatDate("morgen"));
    }

    @Test
    public void testAmountsAndNumbers() {
        assertEquals("1.000,00 \u20ac", ToolArgumentPresenter.formatAmount("1000", null));
        assertEquals("1.000,50 \u20ac", ToolArgumentPresenter.formatAmount("1000.5", "EUR"));
        assertEquals("1.000,50 \u20ac", ToolArgumentPresenter.formatAmount("1.000,50", null));
        assertEquals("150,00 CHF", ToolArgumentPresenter.formatAmount("150", "chf"));
        assertEquals("abc", ToolArgumentPresenter.formatAmount("abc", null));
        assertEquals("19", ToolArgumentPresenter.formatNumber("19"));
        assertEquals("5,5", ToolArgumentPresenter.formatNumber("5.5"));
    }

    @Test
    public void testFallbackLabel() {
        assertEquals("Maximale Trefferzahl", ToolArgumentPresenter.fallbackLabel("Maximale Trefferzahl. Standard und Obergrenze: 50", "maxResults"));
        assertEquals("Maximale Anzahl der vom Dokumentanfang\u2026",
                ToolArgumentPresenter.fallbackLabel("Optional: maximale Anzahl der vom Dokumentanfang zurückzugebenden Zeichen", "maxChars"));
        assertEquals("Ordnerpfad der Vorlage", ToolArgumentPresenter.fallbackLabel("Ordnerpfad der Vorlage (z.B. / oder /Vertragsrecht)", "templateFolder"));
        assertEquals("foo", ToolArgumentPresenter.fallbackLabel(null, "foo"));
        assertEquals("foo", ToolArgumentPresenter.fallbackLabel("  ", "foo"));
    }

    @Test
    public void testClaimComponentPresentation() {
        ToolDefinition def = new ToolDefinition("add_claim_component", "test", Arrays.asList(
                new ToolParameter("ledgerId", "string", "ID des Forderungskontos", true),
                new ToolParameter("type", "string", "Art der Position", true),
                new ToolParameter("amount", "string", "Betrag", true),
                new ToolParameter("interestType", "string", "Zinsart", false),
                new ToolParameter("interestRate", "string", "Zinssatz", false),
                new ToolParameter("interestFrom", "string", "Zinsbeginn", false),
                new ToolParameter("paymentClaim", "string", "Entgeltforderung", false)));
        String json = "{\"paymentClaim\":\"true\",\"interestFrom\":\"2026-04-01\",\"interestRate\":\"9\","
                + "\"interestType\":\"BASIS_RELATED\",\"amount\":\"1000.00\",\"type\":\"main_claim\",\"ledgerId\":\"L1\",\"comment\":\"\"}";

        List<PresentedArgument> rows = new ToolArgumentPresenter(null).present(def, "add_claim_component", json);

        // definition order, empty comment left out
        assertEquals(7, rows.size());
        assertEquals("ledgerId", rows.get(0).getName());
        assertEquals("paymentClaim", rows.get(6).getName());

        assertEquals("Art der Position", find(rows, "type").getLabel());
        assertEquals("Hauptforderung", find(rows, "type").getValue());
        assertEquals("1.000,00 \u20ac", find(rows, "amount").getValue());
        assertEquals("Basiszins + Aufschlag", find(rows, "interestType").getValue());
        assertEquals("9 Prozentpunkte über dem Basiszinssatz", find(rows, "interestRate").getValue());
        assertEquals("01.04.2026", find(rows, "interestFrom").getValue());
        assertEquals("Ja", find(rows, "paymentClaim").getValue());
        assertEquals(Kind.BOOLEAN, find(rows, "paymentClaim").getKind());
        // the raw value stays visible in the tooltip
        assertTrue(find(rows, "interestFrom").getTooltip().contains("2026-04-01"));
    }

    @Test
    public void testIdResolution() {
        ToolDefinition def = new ToolDefinition("create_claim_ledger", "test", Arrays.asList(
                new ToolParameter("caseId", "string", "Interne ID der Akte", true),
                new ToolParameter("creditorContactId", "string", "Gläubiger", false),
                new ToolParameter("debtorContactId", "string", "Schuldner", false)));
        String json = "{\"caseId\":\"c1\",\"creditorContactId\":\"k1\",\"debtorContactId\":\"k1, unknown, boom\",\"extra\":\"x\"}";

        List<PresentedArgument> rows = new ToolArgumentPresenter(RESOLVER).present(def, "create_claim_ledger", json);

        assertEquals("123/26 \u00b7 M\u00fcller ./. Schmidt", find(rows, "caseId").getValue());
        assertEquals("Akte", find(rows, "caseId").getLabel());
        assertEquals("Max Mustermann", find(rows, "creditorContactId").getValue());
        // unknown IDs and failing lookups are shown as passed
        assertEquals("Max Mustermann\nunknown\nboom", find(rows, "debtorContactId").getValue());
        // arguments unknown to the definition come last, labelled with their name
        assertEquals("extra", rows.get(rows.size() - 1).getName());
        assertEquals("extra", rows.get(rows.size() - 1).getLabel());
    }

    @Test
    public void testSetTagIdDependsOnTarget() {
        String json = "{\"target\":\"document\",\"id\":\"d1\",\"tagName\":\"Entwurf\"}";
        List<PresentedArgument> rows = new ToolArgumentPresenter(RESOLVER).present(null, "set_tag", json);
        assertEquals("Dokument", find(rows, "target").getValue());
        assertEquals("Dokument", find(rows, "id").getLabel());
        assertEquals("Vollmacht.pdf", find(rows, "id").getValue());
    }

    @Test
    public void testFormatArgumentForSummaries() throws Exception {
        org.json.simple.JsonObject args = (org.json.simple.JsonObject) org.json.simple.Jsoner.deserialize(
                "{\"amount\":\"150\",\"paymentDate\":\"2026-12-15\",\"type\":\"PRECOURT_REMINDER_COSTS\","
                + "\"interestType\":\"FIXED\",\"interestRate\":\"5.5\",\"beginDate\":\"2026-03-01T09:30:00\",\"name\":\" \"}");
        assertEquals("150,00 \u20ac", ToolArgumentPresenter.formatArgument("book_claim_payment", "amount", args));
        assertEquals("15.12.2026", ToolArgumentPresenter.formatArgument("book_claim_payment", "paymentDate", args));
        assertEquals("Mahnkosten", ToolArgumentPresenter.formatArgument("add_claim_component", "type", args));
        assertEquals("5,5 %", ToolArgumentPresenter.formatArgument("add_claim_component", "interestRate", args));
        assertEquals("01.03.2026 09:30", ToolArgumentPresenter.formatArgument("create_event", "beginDate", args));
        assertEquals("", ToolArgumentPresenter.formatArgument("create_event", "name", args));
        assertEquals("", ToolArgumentPresenter.formatArgument("create_event", "missing", args));
        assertEquals("", ToolArgumentPresenter.formatArgument("create_event", "missing", null));
    }

    @Test
    public void testInvalidJson() {
        assertTrue(new ToolArgumentPresenter(null).present(null, "x", "not json").isEmpty());
        assertTrue(new ToolArgumentPresenter(null).present(null, "x", "[1,2]").isEmpty());
        assertTrue(new ToolArgumentPresenter(null).present(null, "x", null).isEmpty());
    }

    @Test
    public void testWithoutResolverIdsStayRaw() {
        List<PresentedArgument> rows = new ToolArgumentPresenter(null).present(null, "get_case", "{\"caseId\":\"c1\"}");
        assertEquals("c1", find(rows, "caseId").getValue());
    }
}
