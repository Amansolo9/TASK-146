package com.eaglepoint.campus.preview;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import java.io.InputStream;

/**
 * Preview loader with two hard memory-control properties:
 *
 *  (1) Downsampling — callers pass target display dimensions; the loader decodes bounds first, picks
 *      an {@link BitmapFactory.Options#inSampleSize} that brings the image to at most 2x the target,
 *      and only then decodes full pixel data. Full-resolution decode never happens for preview-size
 *      requests.
 *
 *  (2) Bounded {@link LruCache} — keyed by {@code source + target dimensions}. Cache size is a
 *      fraction of available JVM memory (default 1/8th) capped at {@link #MAX_CACHE_BYTES}. When
 *      configured the cap keeps peak incremental preview memory under 20 MB as required by PRD §18.
 *
 * All decode operations are intended to be invoked off the main thread (ViewModel/UseCase layer).
 */
public final class PreviewLoader {
    /** Hard cap on cache bytes (PRD-required preview memory ceiling). */
    public static final int MAX_CACHE_BYTES = 20 * 1024 * 1024;

    public interface StreamSource { InputStream open() throws Exception; }

    private final LruCache<String, Bitmap> cache;
    private final int defaultMaxBytes;

    public PreviewLoader() { this(computeDefaultBytes()); }

    public PreviewLoader(int maxBytes) {
        this.defaultMaxBytes = Math.min(Math.max(1 * 1024 * 1024, maxBytes), MAX_CACHE_BYTES);
        this.cache = new LruCache<String, Bitmap>(defaultMaxBytes) {
            @Override protected int sizeOf(String key, Bitmap value) {
                return value == null ? 0 : value.getByteCount();
            }
        };
    }

    private static int computeDefaultBytes() {
        long max = Runtime.getRuntime().maxMemory();
        int eighth = (int) Math.min(Integer.MAX_VALUE, max / 8);
        return Math.min(eighth, MAX_CACHE_BYTES);
    }

    public int maxSizeBytes() { return defaultMaxBytes; }
    public int currentSizeBytes() { return cache.size(); }
    public Bitmap peek(String key) { return cache.get(key); }
    public void clear() { cache.evictAll(); }

    public Bitmap load(String sourceKey, StreamSource source, int targetW, int targetH) throws Exception {
        if (sourceKey == null || source == null) return null;
        String key = cacheKey(sourceKey, targetW, targetH);
        Bitmap cached = cache.get(key);
        if (cached != null && !cached.isRecycled()) return cached;

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = source.open()) { BitmapFactory.decodeStream(in, null, bounds); }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, targetW, targetH);
        opts.inPreferredConfig = Bitmap.Config.RGB_565; // halve per-pixel cost for previews

        Bitmap bm;
        try (InputStream in = source.open()) {
            bm = BitmapFactory.decodeStream(in, null, opts);
        }
        if (bm != null) cache.put(key, bm);
        return bm;
    }

    public static int computeInSampleSize(int srcW, int srcH, int targetW, int targetH) {
        if (targetW <= 0 || targetH <= 0 || srcW <= 0 || srcH <= 0) return 1;
        int sample = 1;
        int halfW = srcW / 2, halfH = srcH / 2;
        while ((halfW / sample) >= targetW && (halfH / sample) >= targetH) sample *= 2;
        return Math.max(1, sample);
    }

    public static String cacheKey(String src, int w, int h) { return src + "@" + w + "x" + h; }
}
