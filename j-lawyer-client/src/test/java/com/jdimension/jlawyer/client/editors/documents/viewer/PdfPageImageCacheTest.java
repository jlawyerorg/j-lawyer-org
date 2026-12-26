package com.jdimension.jlawyer.client.editors.documents.viewer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.image.BufferedImage;
import org.junit.Test;

public class PdfPageImageCacheTest {

    // 10 x 10 pixels = 400 bytes
    private static BufferedImage image() {
        return new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
    }

    @Test
    public void evictsLeastRecentlyUsedBeyondBudget() {
        PdfPageImageCache cache = new PdfPageImageCache(1200);
        cache.put(0, image(), 1);
        cache.put(1, image(), 1);
        cache.put(2, image(), 1);
        assertEquals(1200, cache.getUsedBytes());

        // touch page 0, so that page 1 is the least recently used one
        assertNotNull(cache.get(0));
        cache.put(3, image(), 1);

        assertNull(cache.get(1));
        assertNotNull(cache.get(0));
        assertNotNull(cache.get(2));
        assertNotNull(cache.get(3));
        assertTrue(cache.getUsedBytes() <= 1200);
    }

    @Test
    public void keepsImageLargerThanBudget() {
        PdfPageImageCache cache = new PdfPageImageCache(100);
        cache.put(0, image(), 1);
        cache.put(1, image(), 1);
        assertNull(cache.get(0));
        assertNotNull(cache.get(1));
        assertEquals(1, cache.size());
    }

    @Test
    public void pinnedPagesAreNotEvicted() {
        PdfPageImageCache cache = new PdfPageImageCache(800);
        cache.put(0, image(), 1);
        cache.put(1, image(), 1);
        cache.setPinned(0, 1);

        // budget exceeded, but pages 0 and 1 are on screen
        cache.put(2, image(), 1);
        assertNotNull(cache.get(0));
        assertNotNull(cache.get(1));
        assertNotNull(cache.get(2));

        // once the view moves on, the former pages become evictable again
        cache.setPinned(2, 2);
        cache.put(3, image(), 1);
        assertNull(cache.get(0));
        assertNull(cache.get(1));
        assertNotNull(cache.get(2));
        assertNotNull(cache.get(3));
        assertEquals(800, cache.getUsedBytes());
    }

    @Test
    public void replaceUpdatesSizeAndGeneration() {
        PdfPageImageCache cache = new PdfPageImageCache(10000);
        cache.put(0, image(), 1);
        cache.put(0, new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), 2);
        assertEquals(800, cache.getUsedBytes());
        assertEquals(2, cache.get(0).generation);
    }

    @Test
    public void removeAndClear() {
        PdfPageImageCache cache = new PdfPageImageCache(10000);
        cache.put(0, image(), 1);
        cache.put(1, image(), 1);
        cache.remove(0);
        assertNull(cache.get(0));
        assertEquals(400, cache.getUsedBytes());
        cache.clear();
        assertEquals(0, cache.size());
        assertEquals(0, cache.getUsedBytes());
    }

    @Test
    public void defaultBudgetIsBounded() {
        long budget = PdfPageImageCache.defaultBudget();
        assertTrue(budget > 0);
        assertTrue(budget <= 192L * 1024L * 1024L);
    }
}
