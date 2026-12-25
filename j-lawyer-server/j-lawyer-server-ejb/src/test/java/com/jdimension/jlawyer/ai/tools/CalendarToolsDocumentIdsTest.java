package com.jdimension.jlawyer.ai.tools;

import java.util.Arrays;
import java.util.List;
import org.json.simple.JsonArray;
import org.json.simple.JsonObject;
import org.junit.Assert;
import org.junit.Test;

/**
 * The documentIds argument of create_event / update_event: absent means unchanged, empty means
 * "remove all links", otherwise a comma-separated string or a JSON array of ids.
 */
public class CalendarToolsDocumentIdsTest {

    @Test
    public void absentArgumentMeansUnchanged() {
        Assert.assertNull(CalendarTools.documentIdsArg(new JsonObject()));
        JsonObject args = new JsonObject();
        args.put("documentIds", null);
        Assert.assertNull(CalendarTools.documentIdsArg(args));
    }

    @Test
    public void emptyStringClearsLinks() {
        JsonObject args = new JsonObject();
        args.put("documentIds", "");
        List<String> ids = CalendarTools.documentIdsArg(args);
        Assert.assertNotNull(ids);
        Assert.assertTrue(ids.isEmpty());
    }

    @Test
    public void commaSeparatedIdsAreTrimmedAndDeduplicated() {
        JsonObject args = new JsonObject();
        args.put("documentIds", " a , b,,a ");
        Assert.assertEquals(Arrays.asList("a", "b"), CalendarTools.documentIdsArg(args));
    }

    @Test
    public void jsonArrayIsAccepted() {
        JsonArray arr = new JsonArray();
        arr.add("x");
        arr.add(" y ");
        arr.add("x");
        arr.add("");
        JsonObject args = new JsonObject();
        args.put("documentIds", arr);
        Assert.assertEquals(Arrays.asList("x", "y"), CalendarTools.documentIdsArg(args));
    }

    @Test
    public void emptyJsonArrayClearsLinks() {
        JsonObject args = new JsonObject();
        args.put("documentIds", new JsonArray());
        List<String> ids = CalendarTools.documentIdsArg(args);
        Assert.assertNotNull(ids);
        Assert.assertTrue(ids.isEmpty());
    }
}
