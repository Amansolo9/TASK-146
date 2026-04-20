package com.eaglepoint.campus;

import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.search.FuzzySearch;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FuzzySearchTest {
    private AssetEntity asset(String title) { AssetEntity a = new AssetEntity(); a.id=title; a.title=title; a.assetTag=title; return a; }

    @Test public void matchesCloseTypos() {
        List<AssetEntity> pool = Arrays.asList(asset("Algebra"), asset("Chemistry"), asset("Biology"));
        List<AssetEntity> got = FuzzySearch.rank(pool, "algbra");
        assertTrue(got.stream().anyMatch(a -> a.title.equals("Algebra")));
    }
    @Test public void rejectsFarTokens() {
        List<AssetEntity> pool = Arrays.asList(asset("Algebra"));
        List<AssetEntity> got = FuzzySearch.rank(pool, "zzzzzzz");
        assertFalse(got.stream().anyMatch(a -> a.title.equals("Algebra")));
    }
}
