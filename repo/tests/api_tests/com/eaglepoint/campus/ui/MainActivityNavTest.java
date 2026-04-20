package com.eaglepoint.campus.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.R;
import com.eaglepoint.campus.ui.main.MainActivity;

import org.hamcrest.CoreMatchers;
import org.junit.Test;
import org.junit.runner.RunWith;

/** MainActivity renders greeting and all five nav buttons when a session exists. */
@RunWith(AndroidJUnit4.class)
public class MainActivityNavTest {

    @Test public void signedInAdmin_showsGreetingAndAllNavButtons() {
        UiTestBase.loginAsAdmin();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.greeting)).check(matches(
                    withText(CoreMatchers.containsString("ADMINISTRATOR"))));
            onView(withId(R.id.goReservations)).check(matches(isDisplayed()));
            onView(withId(R.id.goParking)).check(matches(isDisplayed()));
            onView(withId(R.id.goAssets)).check(matches(isDisplayed()));
            onView(withId(R.id.goOps)).check(matches(isDisplayed()));
            onView(withId(R.id.goReports)).check(matches(isDisplayed()));
        }
    }
}
