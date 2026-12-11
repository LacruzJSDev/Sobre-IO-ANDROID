package dev.lacruzjs.sobreio.navigation

import androidx.navigation3.runtime.NavKey
import dev.lacruzjs.sobreio.ui.group.GroupTab
import kotlin.test.Test
import kotlin.test.assertEquals

class InitialBackStackTest {

    @Test
    fun withoutLastGroupItStartsOnGroups() {
        assertEquals(listOf<NavKey>(Groups), initialBackStack(null))
    }

    @Test
    fun withLastGroupItIsTheOnlyRoot() {
        assertEquals(listOf<NavKey>(Group("g1")), initialBackStack("g1"))
    }

    @Test
    fun backFromTheGroupRootGoesNowhere() {
        val stack = mutableListOf<NavKey>(Group("g1"))
        stack.popToPrevious()
        assertEquals(listOf<NavKey>(Group("g1")), stack)
    }

    @Test
    fun theMenuLeavesOnlyGroupsWithNoWayBack() {
        val stack = mutableListOf<NavKey>(Group("g1"))
        stack.showOnlyGroups()
        assertEquals(listOf<NavKey>(Groups), stack)
        stack.popToPrevious()
        assertEquals(listOf<NavKey>(Groups), stack)
    }

    @Test
    fun openingAGroupReplacesEverything() {
        val stack = mutableListOf<NavKey>(Group("g1"), Groups, GroupForm(null))
        stack.openGroup("g2")
        assertEquals(listOf<NavKey>(Group("g2")), stack)
    }

    @Test
    fun aGoneGroupLeavesOnlyGroups() {
        val stack = mutableListOf<NavKey>(Group("g1"), GroupSettings("g1"))
        stack.showOnlyGroups()
        assertEquals(listOf<NavKey>(Groups), stack)
    }

    @Test
    fun openingADetailPushesItAboveTheList() {
        val stack = mutableListOf<NavKey>(Group("g1"))
        stack.openDetail(AccountDetail("g1", "a1"))
        assertEquals(listOf<NavKey>(Group("g1"), AccountDetail("g1", "a1")), stack)
    }

    @Test
    fun openingAnotherDetailReplacesTheOpenOne() {
        val stack = mutableListOf<NavKey>(Group("g1"), AccountDetail("g1", "a1"))
        stack.openDetail(AccountDetail("g1", "a2"))
        assertEquals(listOf<NavKey>(Group("g1"), AccountDetail("g1", "a2")), stack)
        stack.openDetail(EnvelopeDetail("g1", "e1"))
        assertEquals(listOf<NavKey>(Group("g1"), EnvelopeDetail("g1", "e1")), stack)
    }

    @Test
    fun openingADetailAlsoDropsTheExtraPanesAboveTheOpenOne() {
        val stack = mutableListOf<NavKey>(
            Group("g1"),
            AccountDetail("g1", "a1"),
            CommitmentDetail("g1", "a1", "c1"),
            AccountMovements("g1", "a1"),
        )
        stack.openDetail(EnvelopeDetail("g1", "e1"))
        assertEquals(listOf<NavKey>(Group("g1"), EnvelopeDetail("g1", "e1")), stack)
    }

    @Test
    fun aFormAboveTheListIsNeverReplaced() {
        val stack = mutableListOf<NavKey>(Group("g1"), AccountForm("g1", null))
        stack.openDetail(AccountDetail("g1", "a1"))
        assertEquals(listOf<NavKey>(Group("g1"), AccountForm("g1", null), AccountDetail("g1", "a1")), stack)
    }

    @Test
    fun theRootStaysWhenReplacingFromGroups() {
        val stack = mutableListOf<NavKey>(Groups, Profile)
        stack.openDetail(Profile)
        assertEquals(listOf<NavKey>(Groups, Profile), stack)
    }

    @Test
    fun closingDetailsLeavesTheListAlone() {
        val stack = mutableListOf<NavKey>(Group("g1"), AccountDetail("g1", "a1"), CommitmentDetail("g1", "a1", "c1"))
        stack.closeDetails()
        assertEquals(listOf<NavKey>(Group("g1")), stack)
    }

    @Test
    fun closingDetailsKeepsTheRootAndIgnoresAListAlone() {
        val stack = mutableListOf<NavKey>(Group("g1"))
        stack.closeDetails()
        assertEquals(listOf<NavKey>(Group("g1")), stack)
    }

    @Test
    fun onlyDetailsAndExtraPanesAreReplacedBesideTheList() {
        val panes = listOf(
            AccountDetail("g", "a"), EnvelopeDetail("g", "e"), GroupSettings("g"), GroupReview("g"),
            Profile, CommitmentDetail("g", "a", "c"), AccountMovements("g", "a"), EnvelopeMovements("g", "e"),
            EnvelopeTransfersOf("g", "e"), Tags("g"), TagMovements("g", "t"),
        )
        val others = listOf(Groups, Group("g"), GroupForm(null), AccountForm("g", null), BankImport("g", "a"), DeleteAccount)

        assertEquals(panes, panes.filter { it.isPaneDetail() })
        assertEquals(emptyList(), others.filter { it.isPaneDetail() })
    }

    @Test
    fun theDefaultDetailIsTheCardPageOfTheTab() {
        val filter = dev.lacruzjs.sobreio.domain.model.MovementFilter(accountId = "a1")
        assertEquals(DefaultDetail("g1", GroupProjection("g1")), defaultDetail("g1", GroupTab.Group, "u1", filter))
        assertEquals(DefaultDetail("g1", AccountsTotal("g1")), defaultDetail("g1", GroupTab.Accounts, "u1", filter))
        assertEquals(DefaultDetail("g1", EnvelopeDetail("g1", "u1")), defaultDetail("g1", GroupTab.Envelopes, "u1", filter))
        assertEquals(DefaultDetail("g1", MovementsReport("g1", filter)), defaultDetail("g1", GroupTab.Movements, "u1", filter))
    }

    @Test
    fun aTabThatDoesNotKnowItsPageYetHasASkeleton() {
        assertEquals(DefaultDetail("g1", null), defaultDetail("g1", GroupTab.Envelopes, null, null))
        assertEquals(DefaultDetail("g1", null), defaultDetail("g1", GroupTab.Movements, "u1", null))
    }

    @Test
    fun theDefaultDetailIsAddedOnlyOnAloneGroup() {
        val default = DefaultDetail("g1", GroupProjection("g1"))
        assertEquals(listOf<NavKey>(Group("g1"), default), listOf<NavKey>(Group("g1")).withDefaultDetail(default))
        // A detail open, Groups, or no default: nothing is added
        val withDetail = listOf<NavKey>(Group("g1"), AccountDetail("g1", "a1"))
        assertEquals(withDetail, withDetail.withDefaultDetail(default))
        assertEquals(listOf<NavKey>(Groups), listOf<NavKey>(Groups).withDefaultDetail(default))
        assertEquals(listOf<NavKey>(Group("g1")), listOf<NavKey>(Group("g1")).withDefaultDetail(null))
    }

    @Test
    fun theDefaultDetailStaysUnderFullScreenEntriesAboveTheGroup() {
        val default = DefaultDetail("g1", GroupProjection("g1"))
        val form = MovementForm("g1", null, null, null)
        assertEquals(
            listOf<NavKey>(Group("g1"), default, form),
            listOf<NavKey>(Group("g1"), form).withDefaultDetail(default),
        )
        val picker = listOf<NavKey>(Group("g1"), GroupForm("g1"), TimeZonePicker("Europe/Madrid"))
        assertEquals(
            listOf<NavKey>(Group("g1"), default, GroupForm("g1"), TimeZonePicker("Europe/Madrid")),
            picker.withDefaultDetail(default),
        )
        // A form over a detail keeps the detail under it: no default page
        val overDetail = listOf<NavKey>(Group("g1"), AccountDetail("g1", "a1"), AccountForm("g1", "a1"))
        assertEquals(overDetail, overDetail.withDefaultDetail(default))
    }

    @Test
    fun closingAFullScreenFormOverTheGroupIsAPop() {
        // NavDisplay animates back only when the new shown stack is the old one minus its top (same root, no divergence)
        val default = DefaultDetail("g1", AccountsTotal("g1"))
        val stack = mutableListOf<NavKey>(Group("g1"), MovementForm("g1", null, null, null))
        val before = stack.withDefaultDetail(default)
        stack.popToPrevious()
        val after = stack.withDefaultDetail(default)
        assertEquals(before.dropLast(1), after)
    }

    @Test
    fun theDefaultDetailNeverEntersTheRealStack() {
        val stack = mutableListOf<NavKey>(Group("g1"))
        stack.withDefaultDetail(DefaultDetail("g1", AccountsTotal("g1")))
        assertEquals(listOf<NavKey>(Group("g1")), stack)
        stack.popToPrevious()
        assertEquals(listOf<NavKey>(Group("g1")), stack)
    }

    @Test
    fun openingACardPageReplacesTheDetailOpen() {
        val stack = mutableListOf<NavKey>(Group("g1"), AccountDetail("g1", "a1"), AccountMovements("g1", "a1"))
        stack.openDetail(AccountsTotal("g1"))
        assertEquals(listOf<NavKey>(Group("g1"), AccountsTotal("g1")), stack)
        stack.closeDetails()
        assertEquals(listOf<NavKey>(Group("g1")), stack)
    }
}
