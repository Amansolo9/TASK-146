package com.eaglepoint.campus.ui;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.ui.main.MainActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;

/**
 * With no active session, MainActivity must redirect to login and finish itself. We assert the
 * activity ends in the DESTROYED state as the defense-in-depth contract.
 */
@RunWith(AndroidJUnit4.class)
public class MainActivitySessionGateTest {

    @Before public void before() { Session.clear(); }
    @After public void after() { Session.clear(); }

    @Test public void nullSession_finishesMainActivity() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            // onCreate runs requireSession(), which calls finish() and redirects; scenario
            // reports the resulting state.
            Lifecycle.State state = scenario.getState();
            assertEquals(Lifecycle.State.DESTROYED, state);
        }
    }
}
