package com.eaglepoint.campus.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

import android.content.Intent;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.ui.reservation.ReservationDetailActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertTrue;

/**
 * End-to-end UI test: log the admin user in through the session, seed a reservation via
 * use-cases, launch the detail activity, and drive a state transition through on-screen buttons.
 */
@RunWith(AndroidJUnit4.class)
public class ReservationDetailUiTest {

    private UserEntity admin;

    @Before public void setUp() {
        CampusApp.get().db().clearAllTables();
        Session.clear();
        admin = com.eaglepoint.campus.TestFactory.admin(CampusApp.get().db());
        Session.set(admin);
    }
    @After public void tearDown() { Session.clear(); }

    @Test public void confirmButton_transitionsDraftToConfirmed() throws Exception {
        com.eaglepoint.campus.TestFactory.seedLotAndSpace(CampusApp.get().db(), "school-a", "lotUI", "spUI");
        ScopePolicy scope = new ScopePolicy(CampusApp.get().db().users());
        CreateReservationUseCase cr = new CreateReservationUseCase(CampusApp.get().db(), scope);
        CreateReservationUseCase.Input in = com.eaglepoint.campus.TestFactory.futureInput("spUI", "school-a");
        Result<ReservationEntity> r = cr.run(admin, in);
        assertTrue(r.ok);

        Intent i = new Intent(ApplicationProvider.getApplicationContext(), ReservationDetailActivity.class);
        i.putExtra("id", r.data.id);
        try (ActivityScenario<ReservationDetailActivity> scenario = ActivityScenario.launch(i)) {
            Thread.sleep(600); // allow VM load
            onView(withId(R.id.confirmBtn)).check(matches(isDisplayed())).perform(click());
            Thread.sleep(800);
        }
        ReservationEntity updated = CampusApp.get().db().reservations().findById(r.data.id);
        assertTrue("expected state=confirmed but was " + updated.state, "confirmed".equals(updated.state));
    }
}
