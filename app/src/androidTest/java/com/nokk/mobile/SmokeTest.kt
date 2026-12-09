package com.nokk.mobile

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/** Prova minima sul dispositivo: l'app si apre e non si chiude subito. */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @Test
    fun lAppSiApre() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertFalse("L'activity si è chiusa subito", activity.isFinishing)
            }
        }
    }
}
