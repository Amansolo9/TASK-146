package com.eaglepoint.campus.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.ui.masterdata.MasterDataActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertTrue;

/** Master data screen renders assets in the signed-in user's school. */
@RunWith(AndroidJUnit4.class)
public class MasterDataActivityUiTest {

    private AssetEntity seedAsset(String tag, String school, String title) {
        AssetEntity a = new AssetEntity();
        a.id = java.util.UUID.randomUUID().toString();
        a.assetTag = tag; a.schoolId = school; a.title = title; a.category = "textbook";
        a.lifecycleStatus = "listed"; a.versionNo = 1;
        a.createdAt = a.updatedAt = System.currentTimeMillis();
        CampusApp.get().db().assets().insert(a);
        return a;
    }

    @Test public void studentSeesOwnSchoolAssets_only() {
        UiTestBase.loginAsStudent("school-a");
        seedAsset("T-A", "school-a", "Algebra");
        seedAsset("T-B", "school-b", "Biology");
        try (ActivityScenario<MasterDataActivity> scenario = ActivityScenario.launch(MasterDataActivity.class)) {
            UiTestBase.waitFor(700);
            onView(withId(R.id.list)).check(matches(isDisplayed()));
            int[] count = new int[]{0};
            scenario.onActivity(a -> {
                RecyclerView rv = a.findViewById(R.id.list);
                count[0] = rv.getAdapter() == null ? 0 : rv.getAdapter().getItemCount();
            });
            assertTrue("student should only see own-school assets, got " + count[0], count[0] == 1);
        }
    }
}
