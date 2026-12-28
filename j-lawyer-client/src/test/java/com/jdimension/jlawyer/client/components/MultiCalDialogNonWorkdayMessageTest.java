package com.jdimension.jlawyer.client.components;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Before;
import org.junit.Test;

/**
 * Confirmation text of the holiday check: names the date and the reason (#3895).
 */
public class MultiCalDialogNonWorkdayMessageTest {

    private Locale previousLocale;

    @Before
    public void setUp() {
        previousLocale = Locale.getDefault();
        useLocale(Locale.GERMANY);
    }

    @After
    public void tearDown() {
        useLocale(previousLocale);
    }

    private static void useLocale(Locale locale) {
        Locale.setDefault(locale);
        ResourceBundle.clearCache(MultiCalDialog.class.getClassLoader());
    }

    private static String message(String date, boolean holiday) throws Exception {
        return MultiCalDialog.getNonWorkdayMessage(new SimpleDateFormat("dd.MM.yyyy").parse(date), holiday);
    }

    private static String german(String date, String dayType) {
        return "Sie haben mit dem " + date + " einen " + dayType + " gew\u00e4hlt - trotzdem verwenden?";
    }

    @Test
    public void namesSaturday() throws Exception {
        assertEquals(german("06.01.2029", "Samstag"), message("06.01.2029", false));
    }

    @Test
    public void namesSunday() throws Exception {
        assertEquals(german("07.01.2029", "Sonntag"), message("07.01.2029", false));
    }

    @Test
    public void namesHolidayOnWeekday() throws Exception {
        assertEquals(german("26.12.2028", "Feiertag"), message("26.12.2028", true));
    }

    @Test
    public void namesHolidayOnWeekend() throws Exception {
        assertEquals(german("06.01.2029", "Samstag und Feiertag"), message("06.01.2029", true));
        assertEquals(german("26.12.2027", "Sonntag und Feiertag"), message("26.12.2027", true));
    }

    @Test
    public void regularWorkdayNeedsNoConfirmation() throws Exception {
        assertNull(message("27.12.2028", false));
    }

    @Test
    public void englishText() throws Exception {
        useLocale(Locale.ENGLISH);
        assertEquals("The selected date 26.12.2028 is a public holiday - proceed with this selection?", message("26.12.2028", true));
    }
}
