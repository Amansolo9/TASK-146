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
import com.eaglepoint.campus.data.entity.OperationTaskEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.ui.ops.OpsBoardActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.UUID;

import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class OpsBoardActivityUiTest {

    @Test public void boardRendersActiveTasks_forAdmin() {
        UserEntity admin = UiTestBase.loginAsAdmin();
        OperationTaskEntity t = new OperationTaskEntity();
        t.id = UUID.randomUUID().toString();
        t.category = "kitchen"; t.priority = 5; t.sequenceNo = 1;
        t.state = "queued"; t.title = "Ticket Alpha";
        t.schoolId = "school-a";
        t.createdAt = t.updatedAt = System.currentTimeMillis();
        CampusApp.get().db().ops().insert(t);

        try (ActivityScenario<OpsBoardActivity> scenario = ActivityScenario.launch(OpsBoardActivity.class)) {
            UiTestBase.waitFor(700);
            onView(withId(R.id.list)).check(matches(isDisplayed()));
            int[] count = new int[]{0};
            scenario.onActivity(a -> {
                RecyclerView rv = a.findViewById(R.id.list);
                count[0] = rv.getAdapter() == null ? 0 : rv.getAdapter().getItemCount();
            });
            assertTrue("admin should see queued task, got " + count[0], count[0] >= 1);
        }
    }
}
