package com.eaglepoint.campus.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.typeText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.R;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.ui.login.LoginActivity;

import org.hamcrest.CoreMatchers;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class LoginActivityE2ETest {

    @Before public void clear() { Session.clear(); }
    @After public void after() { Session.clear(); }

    @Test public void wrongPassword_showsError_andLeavesSessionNull() {
        try (ActivityScenario<LoginActivity> scenario = ActivityScenario.launch(LoginActivity.class)) {
            onView(withId(R.id.username)).perform(typeText("admin"), closeSoftKeyboard());
            onView(withId(R.id.password)).perform(typeText("wrong-pw"), closeSoftKeyboard());
            onView(withId(R.id.loginBtn)).perform(click());
            // Busy-wait briefly for io executor.
            waitUp(1500);
            onView(withId(R.id.status)).check(matches(
                    CoreMatchers.anyOf(withText(CoreMatchers.containsString("AUTH_INVALID")),
                                       withText(CoreMatchers.containsString("invalid")))));
            org.junit.Assert.assertNull(Session.current());
        }
    }

    @Test public void correctAdminLogin_setsSession() {
        try (ActivityScenario<LoginActivity> scenario = ActivityScenario.launch(LoginActivity.class)) {
            onView(withId(R.id.username)).perform(typeText("admin"), closeSoftKeyboard());
            onView(withId(R.id.password)).perform(typeText("admin"), closeSoftKeyboard());
            onView(withId(R.id.loginBtn)).perform(click());
            waitUp(1500);
            org.junit.Assert.assertNotNull(Session.current());
            org.junit.Assert.assertEquals("ADMINISTRATOR", Session.current().role);
        }
    }

    private static void waitUp(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }
}
