package com.eaglepoint.campus.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.R;
import com.eaglepoint.campus.TestFactory;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.ui.reports.ReportsActivity;

import org.hamcrest.CoreMatchers;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertTrue;

/** Reports activity KPI render + Run filter produces rows. */
@RunWith(AndroidJUnit4.class)
public class ReportsActivityUiTest {

    @Test public void kpiAndRun_render_andProduceRows() {
        UserEntity admin = UiTestBase.loginAsAdmin();
        ScopePolicy scope = new ScopePolicy(CampusApp.get().db().users());
        TestFactory.seedLotAndSpace(CampusApp.get().db(), "school-a", "lotR", "spR");
        UserEntity student = TestFactory.student(CampusApp.get().db(), "school-a");
        CreateReservationUseCase cr = new CreateReservationUseCase(CampusApp.get().db(), scope);
        ConfirmReservationUseCase cf = new ConfirmReservationUseCase(CampusApp.get().db(), scope);
        com.eaglepoint.campus.domain.Result<?> r = cr.run(student, TestFactory.futureInput("spR", "school-a"));
        cf.run(student, ((com.eaglepoint.campus.data.entity.ReservationEntity) r.data).confirmationToken);

        try (ActivityScenario<ReportsActivity> scenario = ActivityScenario.launch(ReportsActivity.class)) {
            UiTestBase.waitFor(700);
            onView(withId(R.id.kpi)).check(matches(
                    withText(CoreMatchers.containsString("draft"))));
            onView(withId(R.id.runBtn)).perform(click());
            UiTestBase.waitFor(800);
            onView(withId(R.id.status)).check(matches(
                    withText(CoreMatchers.containsString("Rows:"))));
            int[] count = new int[]{0};
            scenario.onActivity(a -> {
                RecyclerView rv = a.findViewById(R.id.list);
                count[0] = rv.getAdapter() == null ? 0 : rv.getAdapter().getItemCount();
            });
            assertTrue("report should have at least 1 row, got " + count[0], count[0] >= 1);
        }
    }
}
