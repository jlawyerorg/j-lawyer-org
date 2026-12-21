package com.jdimension.jlawyer.client.editors.documents.viewer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import org.junit.Test;

public class PdfPageLayoutModelTest {

    private static final float A4_W = 595f;
    private static final float A4_H = 842f;

    private static PdfPageLayoutModel portraitPages(int count) {
        float[] w = new float[count];
        float[] h = new float[count];
        Arrays.fill(w, A4_W);
        Arrays.fill(h, A4_H);
        return new PdfPageLayoutModel(w, h);
    }

    @Test
    public void iconSizeFitsAvailableHeightAndZoom() {
        int[] size = PdfPageLayoutModel.computeIconSize(A4_W, A4_H, 800, 100);
        assertEquals(800, size[1]);
        assertEquals((int) (A4_W * (800f / A4_H)), size[0]);

        int[] zoomed = PdfPageLayoutModel.computeIconSize(A4_W, A4_H, 800, 200);
        assertEquals(1600, zoomed[1]);
    }

    @Test
    public void pageFillsViewHeightAt100Percent() {
        PdfPageLayoutModel m = portraitPages(1);
        m.setComponentMetrics(40, 30, 0, 0);
        m.layout(900, 100);
        assertEquals(870, m.getIconHeight(0));
        assertEquals(900, m.getSlotHeight(0));
        assertEquals(900, m.getTotalHeight());
    }

    @Test
    public void iconSizeUsesMinimumHeight() {
        int[] size = PdfPageLayoutModel.computeIconSize(A4_W, A4_H, 0, 100);
        assertEquals(400, size[1]);
    }

    @Test
    public void landscapePagesAreShrunk() {
        int[] size = PdfPageLayoutModel.computeIconSize(A4_H, A4_W, 800, 100);
        assertTrue(size[0] > size[1]);
        assertEquals((int) (800 / (297f / 210f)), size[1]);
    }

    @Test
    public void offsetsArePrefixSums() {
        PdfPageLayoutModel m = portraitPages(3);
        m.setComponentMetrics(20, 10, 0, 0);
        // the page component including its overhead fills the view height at 100%
        m.layout(810, 100);
        int slot = 800 + 10;
        assertEquals(0, m.topOf(0));
        assertEquals(slot, m.topOf(1));
        assertEquals(2 * slot, m.topOf(2));
        assertEquals(3 * slot, m.getTotalHeight());
        assertEquals(slot, m.getSlotHeight(1));
        assertEquals(m.getIconWidth(0) + 20, m.getSlotWidth(0));
        assertEquals(m.getIconWidth(0) + 20, m.getMaxSlotWidth());
    }

    @Test
    public void minimumSlotSizeApplies() {
        PdfPageLayoutModel m = portraitPages(2);
        m.setComponentMetrics(0, 0, 5000, 2000);
        m.layout(800, 25);
        assertEquals(2000, m.getSlotHeight(0));
        assertEquals(5000, m.getSlotWidth(0));
        assertEquals(4000, m.getTotalHeight());
    }

    @Test
    public void pageAtFindsPageAndClamps() {
        PdfPageLayoutModel m = portraitPages(3);
        m.setComponentMetrics(0, 0, 0, 0);
        m.layout(800, 100);
        assertEquals(0, m.pageAt(-5));
        assertEquals(0, m.pageAt(0));
        assertEquals(0, m.pageAt(799));
        assertEquals(1, m.pageAt(800));
        assertEquals(2, m.pageAt(1600));
        assertEquals(2, m.pageAt(100000));
        assertEquals(0, m.topOf(-1));
        assertEquals(1600, m.topOf(99));
    }

    @Test
    public void mixedPageSizes() {
        PdfPageLayoutModel m = new PdfPageLayoutModel(new float[]{A4_W, A4_H, A4_W}, new float[]{A4_H, A4_W, A4_H});
        m.setComponentMetrics(0, 0, 0, 0);
        m.layout(800, 100);
        int landscapeHeight = m.getIconHeight(1);
        assertTrue(landscapeHeight < 800);
        assertEquals(800 + landscapeHeight, m.topOf(2));
        assertEquals(1, m.pageAt(800 + landscapeHeight - 1));
    }

    @Test
    public void largeDocument() {
        int count = 5000;
        PdfPageLayoutModel m = portraitPages(count);
        m.setComponentMetrics(0, 10, 0, 0);
        m.layout(810, 100);
        int slot = 810;
        assertEquals(count * slot, m.getTotalHeight());
        assertEquals(4321, m.pageAt(4321 * slot + 5));
        assertEquals(4321 * slot, m.topOf(4321));
        assertEquals(count - 1, m.pageAt(m.getTotalHeight() - 1));
    }

    @Test
    public void emptyDocument() {
        PdfPageLayoutModel m = portraitPages(0);
        m.layout(800, 100);
        assertEquals(0, m.getPageCount());
        assertEquals(0, m.getTotalHeight());
        assertEquals(0, m.pageAt(100));
        assertEquals(0, m.topOf(3));
    }
}
