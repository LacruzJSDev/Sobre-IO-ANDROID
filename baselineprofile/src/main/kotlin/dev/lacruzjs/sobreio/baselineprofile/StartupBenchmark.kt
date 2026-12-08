package dev.lacruzjs.sobreio.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cold start until the last group shows its figures (`timeToFullDisplayMs`, from `ReportDrawnWhen` in the Group tab),
 * without and with the baseline profile: `./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest` with the
 * demo account (README, "Perfil de arranque"). Includes the database's answers, so compare runs on the same stack.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun startupWithoutProfile() = startup(CompilationMode.None())

    @Test
    fun startupWithBaselineProfile() = startup(CompilationMode.Partial(BaselineProfileMode.Require))

    private fun startup(mode: CompilationMode) = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = mode,
        startupMode = StartupMode.COLD,
        iterations = 8,
        setupBlock = {
            // Signed in and inside the group, so every measured launch opens it straight away
            pressHome()
            startActivityAndWait()
            ensureInGroup()
            pressHome()
        },
    ) {
        startActivityAndWait()
        waitForFigures()
    }
}
