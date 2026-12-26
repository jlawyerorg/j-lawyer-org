/*
 *                     GNU AFFERO GENERAL PUBLIC LICENSE
 *                        Version 3, 19 November 2007
 */
package com.jdimension.jlawyer.client.utils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.Assert;
import org.junit.Test;

public class AttachmentSaveHelperTest {

    @Test
    public void nextFreeNameAppendsCounterBeforeExtension() {
        Assert.assertEquals("Anlage (1).pdf", AttachmentSaveHelper.nextFreeName("Anlage.pdf", n -> false));
    }

    @Test
    public void nextFreeNameSkipsTakenNames() {
        Set<String> taken = new HashSet<>(Arrays.asList("Anlage (1).pdf", "Anlage (2).pdf"));
        Assert.assertEquals("Anlage (3).pdf", AttachmentSaveHelper.nextFreeName("Anlage.pdf", taken::contains));
    }

    @Test
    public void nextFreeNameWithoutExtension() {
        Assert.assertEquals("README (1)", AttachmentSaveHelper.nextFreeName("README", n -> false));
        Assert.assertEquals(".htaccess (1)", AttachmentSaveHelper.nextFreeName(".htaccess", n -> false));
    }

    @Test
    public void nextFreeNameUsesLastDot() {
        Assert.assertEquals("archiv.tar (1).gz", AttachmentSaveHelper.nextFreeName("archiv.tar.gz", n -> false));
    }

    @Test
    public void toLocalFileNameReplacesInvalidCharactersOnly() {
        Assert.assertEquals("Schriftsatz Müller_Meier.pdf", AttachmentSaveHelper.toLocalFileName("Schriftsatz Müller/Meier.pdf"));
        Assert.assertEquals("a_b_c_d_e_f_g_h_i.txt", AttachmentSaveHelper.toLocalFileName("a\\b:c*d?e\"f<g>h|i.txt"));
    }

    @Test
    public void toLocalFileNameStripsTrailingDotsAndHandlesEmpty() {
        Assert.assertEquals("Anlage", AttachmentSaveHelper.toLocalFileName("Anlage. . "));
        Assert.assertEquals("Anhang", AttachmentSaveHelper.toLocalFileName("  "));
        Assert.assertEquals("Anhang", AttachmentSaveHelper.toLocalFileName(null));
    }
}
