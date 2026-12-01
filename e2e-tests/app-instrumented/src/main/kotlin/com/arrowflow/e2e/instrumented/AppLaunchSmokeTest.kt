package com.arrowflow.e2e.instrumented

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLaunchSmokeTest {
    @Test
    fun appLaunchesCleanlyWithTargetPackage() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val targetContext = instrumentation.targetContext
        assertThat(targetContext.packageName).isEqualTo(EXPECTED_PACKAGE)

        val launchIntent =
            targetContext.packageManager
                .getLaunchIntentForPackage(targetContext.packageName)
                ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK) }
        assertThat(launchIntent).isNotNull()

        ActivityScenario.launch<android.app.Activity>(launchIntent).use { scenario ->
            scenario.onActivity { activity ->
                assertThat(activity.isFinishing).isFalse()
            }
        }
    }

    private companion object {
        const val EXPECTED_PACKAGE = "com.arrowflow.app"
    }
}
