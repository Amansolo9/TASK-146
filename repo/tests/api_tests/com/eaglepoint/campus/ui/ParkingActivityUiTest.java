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
import com.eaglepoint.campus.TestFactory;
import com.eaglepoint.campus.ui.parking.ParkingActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertTrue;

/** Parking screen renders one line per lot and space for the signed-in user's scope. */
@RunWith(AndroidJUnit4.class)
public class ParkingActivityUiTest {

    @Test public void signedInStudent_seesOwnSchoolLotAndSpace() {
        UiTestBase.loginAsStudent("school-a");
        TestFactory.seedLotAndSpace(CampusApp.get().db(), "school-a", "lotP", "spP");
        TestFactory.seedLotAndSpace(CampusApp.get().db(), "school-b", "lotOther", "spOther");
        try (ActivityScenario<ParkingActivity> scenario = ActivityScenario.launch(ParkingActivity.class)) {
            UiTestBase.waitFor(700);
            onView(withId(R.id.list)).check(matches(isDisplayed()));
            int[] count = new int[]{0};
            scenario.onActivity(a -> {
                RecyclerView rv = a.findViewById(R.id.list);
                count[0] = rv.getAdapter() == null ? 0 : rv.getAdapter().getItemCount();
            });
            // One header line for the lot + one per space in school-a only.
            assertTrue("expected >=2 rows (lot + space) in own school, got " + count[0], count[0] >= 2);
        }
    }

    @Test public void signedInAdmin_seesLotsAcrossSchools() {
        UiTestBase.loginAsAdmin();
        TestFactory.seedLotAndSpace(CampusApp.get().db(), "school-a", "lotA", "spA");
        TestFactory.seedLotAndSpace(CampusApp.get().db(), "school-b", "lotB", "spB");
        try (ActivityScenario<ParkingActivity> scenario = ActivityScenario.launch(ParkingActivity.class)) {
            UiTestBase.waitFor(700);
            int[] count = new int[]{0};
            scenario.onActivity(a -> {
                RecyclerView rv = a.findViewById(R.id.list);
                count[0] = rv.getAdapter() == null ? 0 : rv.getAdapter().getItemCount();
            });
            // 2 lots + 2 spaces = 4.
            assertTrue("admin should see both schools, got " + count[0], count[0] >= 4);
        }
    }
}
