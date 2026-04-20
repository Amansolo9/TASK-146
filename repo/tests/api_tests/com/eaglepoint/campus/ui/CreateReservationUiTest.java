package com.eaglepoint.campus.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.R;
import com.eaglepoint.campus.TestFactory;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.ui.reservation.CreateReservationActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

import static org.junit.Assert.assertEquals;

/** Tapping Submit with a seeded parking space persists a draft reservation. */
@RunWith(AndroidJUnit4.class)
public class CreateReservationUiTest {

    @Test public void submitButton_createsDraftReservation() {
        UiTestBase.loginAsStudent("school-a");
        TestFactory.seedLotAndSpace(CampusApp.get().db(), "school-a", "lotC", "spC");
        try (ActivityScenario<CreateReservationActivity> scenario =
                     ActivityScenario.launch(CreateReservationActivity.class)) {
            UiTestBase.waitFor(500); // let resource spinner load
            onView(withId(R.id.submitBtn)).perform(click());
            UiTestBase.waitFor(800);
        }
        List<ReservationEntity> rows = CampusApp.get().db().reservations().pageByFilter(
                "school-a", null, null, 0L, Long.MAX_VALUE, 10, 0);
        assertEquals(1, rows.size());
        assertEquals("draft", rows.get(0).state);
        assertEquals("spC", rows.get(0).resourceId);
    }
}
