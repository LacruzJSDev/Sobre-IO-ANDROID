package dev.lacruzjs.sobreio.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the app's baseline profile: `./gradlew :app:generateReleaseBaselineProfile` with the demo account
 * (README, "Perfil de arranque"). The code a launch and the first minute run is compiled ahead of time on install.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startAndTourTheGroup() = rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        ensureInGroup()
        tourTheGroup()
    }
}
