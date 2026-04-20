package com.eaglepoint.campus.search;

import com.eaglepoint.campus.data.entity.AssetEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic fuzzy match using bounded Levenshtein on lowercased strings.
 * Returns records whose best match distance is <= max(2, query.length/3).
 * Documented in ASSUMPTIONS.md.
 */
public final class FuzzySearch {
    public static List<AssetEntity> rank(List<AssetEntity> pool, String rawQuery) {
        final String q = rawQuery == null ? "" : rawQuery.toLowerCase(Locale.US).trim();
        if (q.isEmpty()) return pool;
        final int threshold = Math.max(2, q.length() / 3);
        List<Scored> scored = new ArrayList<>();
        for (AssetEntity a : pool) {
            int dTitle = a.title == null ? Integer.MAX_VALUE : bestSubstringDistance(a.title.toLowerCase(Locale.US), q);
            int dTag = a.assetTag == null ? Integer.MAX_VALUE : bestSubstringDistance(a.assetTag.toLowerCase(Locale.US), q);
            int d = Math.min(dTitle, dTag);
            if (d <= threshold) scored.add(new Scored(a, d));
        }
        scored.sort(Comparator.comparingInt(s -> s.d));
        List<AssetEntity> out = new ArrayList<>();
        for (Scored s : scored) out.add(s.a);
        return out;
    }

    public static int bestSubstringDistance(String hay, String needle) {
        if (hay.contains(needle)) return 0;
        int best = Integer.MAX_VALUE;
        int n = needle.length();
        int window = Math.min(hay.length(), n + 2);
        for (int i = 0; i + n <= hay.length(); i++) {
            int end = Math.min(hay.length(), i + window);
            best = Math.min(best, levenshtein(hay.substring(i, end), needle));
        }
        if (best == Integer.MAX_VALUE) best = levenshtein(hay, needle);
        return best;
    }

    static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i-1) == b.charAt(j-1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j-1] + 1, prev[j] + 1), prev[j-1] + cost);
            }
            int[] tmp = prev; prev = cur; cur = tmp;
        }
        return prev[b.length()];
    }

    private static class Scored { final AssetEntity a; final int d; Scored(AssetEntity a, int d) { this.a=a; this.d=d; } }
    private FuzzySearch() {}
}
