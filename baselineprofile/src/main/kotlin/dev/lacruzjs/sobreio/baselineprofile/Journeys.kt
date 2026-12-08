package dev.lacruzjs.sobreio.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

internal const val PACKAGE = "dev.lacruzjs.sobreio"

/** The group the tour opens: the big demo group of `Sobre-IO-DB` (`tools/demo-seed.sh --big`). */
private const val GROUP = "Casa grande"
private const val WAIT_MS = 20_000L

// Texts in either language of the app, so the tour works whatever the device language
private val tabGroup = text("Grupo|Group")
private val tabAccounts = text("Cuentas|Accounts")
private val tabEnvelopes = text("Sobres|Envelopes")
private val tabMovements = text("Movimientos|Movements")
// A Compose button is a clickable node with its label in a child, unlike the screen title with the same words
private val signInButton = By.clickable(true).hasDescendant(text("Iniciar sesión|Sign in"))
private val emailField = By.clazz("android.widget.EditText")

/** Any money figure on screen: the tab has painted its data, not the skeleton. */
internal val aFigure: BySelector = By.text(Pattern.compile(".*€.*"))

private fun text(pattern: String): BySelector = By.text(Pattern.compile(pattern))

/**
 * Leaves the app inside [GROUP]: signs in with the demo account when the session is gone (the test run installs the app
 * afresh) and opens the group when the launch lands on the list. The credentials are instrumentation arguments, never
 * in the code: `-Pandroid.testInstrumentationRunnerArguments.sobreioEmail=…` and `…sobreioPassword=…` (README,
 * "Perfil de arranque"); the demo account only exists in the local stack.
 */
internal fun MacrobenchmarkScope.ensureInGroup() {
    device.wait(Until.hasObject(By.pkg(PACKAGE).depth(0)), WAIT_MS)
    val start = System.currentTimeMillis()
    while (System.currentTimeMillis() - start < WAIT_MS) {
        when {
            device.hasObject(tabMovements) -> return
            device.hasObject(signInButton) -> signIn()
            device.hasObject(text(GROUP)) -> device.findObject(text(GROUP)).click()
        }
        device.waitForIdle()
        Thread.sleep(300)
    }
    error("The app did not reach the group '$GROUP'")
}

private fun MacrobenchmarkScope.signIn() {
    val args = InstrumentationRegistry.getArguments()
    val email = args.getString("sobreioEmail")
    val password = args.getString("sobreioPassword")
    requireNotNull(email) { "Pass the demo account: -Pandroid.testInstrumentationRunnerArguments.sobreioEmail=…" }
    requireNotNull(password) { "Pass the demo account: -Pandroid.testInstrumentationRunnerArguments.sobreioPassword=…" }
    val fields = device.wait(Until.findObjects(emailField), WAIT_MS)
    fields[0].text = email
    fields[1].text = password
    device.findObject(signInButton).click()
    device.wait(Until.gone(signInButton), WAIT_MS)
}

/** Waits until the tab on display shows its figures. */
internal fun MacrobenchmarkScope.waitForFigures() {
    device.wait(Until.hasObject(aFigure), WAIT_MS)
    device.waitForIdle()
}

/** What a user does after opening the app: the Group tab, then every tab, scrolling the long ones. */
internal fun MacrobenchmarkScope.tourTheGroup() {
    waitForFigures()
    scrollDownAndUp()
    for (tab in listOf(tabAccounts, tabEnvelopes, tabMovements)) {
        device.findObject(tab)?.click()
        waitForFigures()
        scrollDownAndUp()
    }
    device.findObject(tabGroup)?.click()
    waitForFigures()
}

private fun MacrobenchmarkScope.scrollDownAndUp() {
    val list = device.findObject(By.scrollable(true)) ?: return
    // Keep away from the screen edges, where a swipe is a system gesture
    list.setGestureMargin(device.displayWidth / 5)
    repeat(2) { list.fling(Direction.DOWN); device.waitForIdle() }
    list.fling(Direction.UP)
    device.waitForIdle()
}
