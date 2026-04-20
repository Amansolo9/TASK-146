package com.eaglepoint.campus;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.preview.PreviewLoader;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class PreviewLoaderTest {

    @Test public void inSampleSize_picksPowerOfTwoBoundedByTarget() {
        assertEquals(8, PreviewLoader.computeInSampleSize(2000, 2000, 200, 200));
        assertEquals(2, PreviewLoader.computeInSampleSize(400, 400, 200, 200));
        assertEquals(1, PreviewLoader.computeInSampleSize(100, 100, 200, 200));
        assertEquals(1, PreviewLoader.computeInSampleSize(0, 0, 200, 200));
    }

    @Test public void previewCache_isBoundedByMaxBytes() {
        PreviewLoader p = new PreviewLoader(1 * 1024 * 1024);
        assertTrue(p.maxSizeBytes() <= PreviewLoader.MAX_CACHE_BYTES);
        assertTrue(p.maxSizeBytes() <= 1 * 1024 * 1024);
    }

    @Test public void cacheKey_disambiguatesBySourceAndSize() {
        String a = PreviewLoader.cacheKey("src", 100, 100);
        String b = PreviewLoader.cacheKey("src", 200, 200);
        String c = PreviewLoader.cacheKey("other", 100, 100);
        assertNotEquals(a, b);
        assertNotEquals(a, c);
    }

    @Test public void cacheSizePeek_noAllocation_returnsNull() {
        PreviewLoader p = new PreviewLoader(1 * 1024 * 1024);
        assertNull(p.peek("nothing"));
        assertEquals(0, p.currentSizeBytes());
    }

    @Test public void maxIsClampedTo20MB() {
        PreviewLoader huge = new PreviewLoader(Integer.MAX_VALUE);
        assertTrue(huge.maxSizeBytes() <= PreviewLoader.MAX_CACHE_BYTES);
    }

    @Test public void downsample_uses_inSampleSize_not_fullDecode() {
        // Regression guard: for a 4000x4000 source targeted at 200x200, we must pick inSampleSize >= 16
        // so decode memory is bounded — never the full-size path.
        int s = PreviewLoader.computeInSampleSize(4000, 4000, 200, 200);
        assertTrue("expected >=16 for 20x downsample request, got " + s, s >= 16);
    }
}
