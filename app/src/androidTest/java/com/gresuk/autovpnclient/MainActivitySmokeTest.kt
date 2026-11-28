package com.gresuk.autovpnclient

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @Test
    fun mainScreenLaunchesAndShowsVpnControls() {
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(withText("AutoVPN Client")).check(matches(isDisplayed()))
            onView(withText("Зберегти та підключити")).check(matches(isDisplayed()))
            onView(withText("Відключити VPN")).check(matches(isDisplayed()))
        }
    }
}
