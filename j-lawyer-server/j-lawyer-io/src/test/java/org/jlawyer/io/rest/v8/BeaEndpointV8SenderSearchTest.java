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

import java.util.Arrays;
import java.util.Collections;
import org.junit.Assert;
import org.junit.Test;

/** Search terms derived from the sender name of a beA message, used to find matching contacts. */
public class BeaEndpointV8SenderSearchTest {

    @Test
    public void surnameOnlyIsSearchedAsIs() {
        Assert.assertEquals(Collections.singletonList("Mustermann"), BeaEndpointV8.senderSearchTerms("Mustermann"));
    }

    @Test
    public void fullPersonNameFallsBackToSurname() {
        Assert.assertEquals(Arrays.asList("Mustermann, Erika (12345 Musterstadt)", "Mustermann"),
                BeaEndpointV8.senderSearchTerms(" Mustermann, Erika (12345 Musterstadt) "));
    }

    @Test
    public void cityWithParenthesesAndShortPostalCode() {
        Assert.assertEquals(Arrays.asList("Mustermann, Erika (15230 Frankfurt (Oder))", "Mustermann"),
                BeaEndpointV8.senderSearchTerms("Mustermann, Erika (15230 Frankfurt (Oder))"));
        Assert.assertEquals(Arrays.asList("Mustermann, Erika (1010 Wien)", "Mustermann"),
                BeaEndpointV8.senderSearchTerms("Mustermann, Erika (1010 Wien)"));
        Assert.assertEquals(Arrays.asList("Mustermann, Erika (12345)", "Mustermann"),
                BeaEndpointV8.senderSearchTerms("Mustermann, Erika (12345)"));
    }

    @Test
    public void personWithoutPostalCodeIsOnlySearchedInFull() {
        Assert.assertEquals(Collections.singletonList("Mustermann, Erika (Musterstadt)"),
                BeaEndpointV8.senderSearchTerms("Mustermann, Erika (Musterstadt)"));
    }

    @Test
    public void organisationWithCommaIsOnlySearchedInFull() {
        Assert.assertEquals(Collections.singletonList("Muster, Beispiel & Partner"),
                BeaEndpointV8.senderSearchTerms("Muster, Beispiel & Partner"));
        Assert.assertEquals(Collections.singletonList("Muster, Beispiel & Partner (mbB)"),
                BeaEndpointV8.senderSearchTerms("Muster, Beispiel & Partner (mbB)"));
    }

    @Test
    public void noSearchTermWithoutName() {
        Assert.assertTrue(BeaEndpointV8.senderSearchTerms(null).isEmpty());
        Assert.assertTrue(BeaEndpointV8.senderSearchTerms("  ").isEmpty());
        Assert.assertEquals(Collections.singletonList(", Erika"), BeaEndpointV8.senderSearchTerms(", Erika"));
    }
}
