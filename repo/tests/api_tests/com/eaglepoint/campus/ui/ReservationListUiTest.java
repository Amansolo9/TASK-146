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
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.ui.reservation.ReservationListActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class ReservationListUiTest {

    @Test public void listRendersSeededReservations_forSignedInStudent() throws Exception {
        UserEntity student = UiTestBase.loginAsStudent("school-a");
        TestFactory.seedLotAndSpace(CampusApp.get().db(), "school-a", "lotL", "spL");
        ScopePolicy scope = new ScopePolicy(CampusApp.get().db().users());
        CreateReservationUseCase cr = new CreateReservationUseCase(CampusApp.get().db(), scope);
        Result<?> r = cr.run(student, TestFactory.futureInput("spL", "school-a"));
        assertTrue(r.ok);

        try (ActivityScenario<ReservationListActivity> scenario =
                     ActivityScenario.launch(ReservationListActivity.class)) {
            UiTestBase.waitFor(700);
            onView(withId(R.id.list)).check(matches(isDisplayed()));
            int[] count = new int[]{0};
            scenario.onActivity(a -> {
                RecyclerView rv = a.findViewById(R.id.list);
                count[0] = rv.getAdapter() == null ? 0 : rv.getAdapter().getItemCount();
            });
            assertEquals(1, count[0]);
        }
    }
}
