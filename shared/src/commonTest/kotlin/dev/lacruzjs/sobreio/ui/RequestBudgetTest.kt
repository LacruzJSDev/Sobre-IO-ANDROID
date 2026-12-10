package dev.lacruzjs.sobreio.ui

import dev.lacruzjs.sobreio.data.cache.CacheScope
import dev.lacruzjs.sobreio.data.cache.CachedAccountDetailRepository
import dev.lacruzjs.sobreio.data.cache.CachedAccountRepository
import dev.lacruzjs.sobreio.data.cache.CachedCalendarRepository
import dev.lacruzjs.sobreio.data.cache.CachedEnvelopeRepository
import dev.lacruzjs.sobreio.data.cache.CachedEnvelopeTransferRepository
import dev.lacruzjs.sobreio.data.cache.CachedGroupRepository
import dev.lacruzjs.sobreio.data.cache.CachedGroupSummaryRepository
import dev.lacruzjs.sobreio.data.cache.CachedMemberRepository
import dev.lacruzjs.sobreio.data.cache.CachedMovementRepository
import dev.lacruzjs.sobreio.data.cache.CachedTagRepository
import dev.lacruzjs.sobreio.data.cache.QueryCache
import dev.lacruzjs.sobreio.data.debug.CacheEvent
import dev.lacruzjs.sobreio.data.debug.RequestObserver
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.domain.model.AccountKind
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.EnvelopeKind
import dev.lacruzjs.sobreio.domain.model.Group
import dev.lacruzjs.sobreio.domain.model.GroupRole
import dev.lacruzjs.sobreio.domain.model.Member
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.MovementKind
import dev.lacruzjs.sobreio.domain.model.MovementSource
import dev.lacruzjs.sobreio.fake.FakeAccountDetailRepository
import dev.lacruzjs.sobreio.fake.FakeAccountRepository
import dev.lacruzjs.sobreio.fake.FakeCalendarRepository
import dev.lacruzjs.sobreio.fake.FakeEnvelopeRepository
import dev.lacruzjs.sobreio.fake.FakeEnvelopeTransferRepository
import dev.lacruzjs.sobreio.fake.FakeGroupRepository
import dev.lacruzjs.sobreio.fake.FakeGroupSummaryRepository
import dev.lacruzjs.sobreio.fake.FakeMemberRepository
import dev.lacruzjs.sobreio.fake.FakeMovementRepository
import dev.lacruzjs.sobreio.fake.FakeTagRepository
import dev.lacruzjs.sobreio.testing.MainDispatcherTest
import dev.lacruzjs.sobreio.ui.accounts.AccountsEvent
import dev.lacruzjs.sobreio.ui.accounts.AccountsViewModel
import dev.lacruzjs.sobreio.ui.envelopes.EnvelopesEvent
import dev.lacruzjs.sobreio.ui.envelopes.EnvelopesViewModel
import dev.lacruzjs.sobreio.ui.groupsummary.GroupSummaryEvent
import dev.lacruzjs.sobreio.ui.groupsummary.GroupSummaryViewModel
import dev.lacruzjs.sobreio.ui.movements.MovementsEvent
import dev.lacruzjs.sobreio.ui.movements.MovementsViewModel
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Request budgets (plan de rendimiento, phase 5): the real ViewModels read through the real cached repositories
 * (`CachedRepositories.kt`) over fakes, and every read that would reach the database is counted. A change that adds a
 * read, reads the same thing twice or reads the catalog again on a money change fails here, so it is a decision and not
 * an accident: update the budget in the same change and say why in its PR.
 */
class RequestBudgetTest : MainDispatcherTest() {

    /** Every read the cache had to send to the database, by its key name, in order. */
    private val fetched = mutableListOf<String>()
    private val cache = QueryCache(
        observer = object : RequestObserver by RequestObserver.None {
            override fun cache(event: CacheEvent, name: String) {
                if (event == CacheEvent.Fetched) fetched += name
            }
        },
    )

    private val group = Group("g1", "Casa", "EUR", role = GroupRole.Owner)
    private val checking = Account("a1", "g1", "Checking", AccountKind.Bank, inEnvelopes = true, balanceCents = 500_000)
    private val unassigned = Envelope("e0", "g1", "Sin asignar", EnvelopeKind.System, 0, 100_000)
    private val food = Envelope("e1", "g1", "Food", EnvelopeKind.Spending, 0, 20_000)
    private val movement = Movement(
        id = "m1", source = MovementSource.Transaction, accountId = "a1", counterAccountId = null, envelopeId = "e1",
        kind = MovementKind.Expense, amountCents = -1_000, date = LocalDate(2026, 11, 14), notes = null, createdBy = "u1",
        createdAt = "2026-11-14T10:00:00+00:00",
    )

    private val groups = CachedGroupRepository(FakeGroupRepository(listOf(group)), cache)
    private val members = CachedMemberRepository(FakeMemberRepository(listOf(Member("u1", "Ana", GroupRole.Owner))), cache)
    private val tags = CachedTagRepository(FakeTagRepository(), cache)
    private val accounts = CachedAccountRepository(FakeAccountRepository(listOf(checking)), cache)
    private val detail = CachedAccountDetailRepository(FakeAccountDetailRepository(), cache)
    private val envelopes = CachedEnvelopeRepository(FakeEnvelopeRepository(listOf(unassigned, food)), cache)
    private val transfers = CachedEnvelopeTransferRepository(FakeEnvelopeTransferRepository(), cache)
    private val summary = CachedGroupSummaryRepository(FakeGroupSummaryRepository(), cache)
    private val calendar = CachedCalendarRepository(FakeCalendarRepository(), cache)
    private val movements = CachedMovementRepository(FakeMovementRepository(listOf(movement)), cache)

    private fun groupTab() = GroupSummaryViewModel("g1", summary, detail, accounts, envelopes, calendar).also {
        it.onEvent(GroupSummaryEvent.GroupLoaded("EUR", canRecord = true))
        it.onEvent(GroupSummaryEvent.Refresh)
    }

    private fun accountsTab() = AccountsViewModel("g1", accounts, members, detail, calendar).also {
        it.onEvent(AccountsEvent.Refresh)
    }

    private fun envelopesTab() = EnvelopesViewModel("g1", envelopes, members, calendar).also {
        it.onEvent(EnvelopesEvent.Refresh)
    }

    private fun movementsTab() = MovementsViewModel(
        groupId = "g1", fixedAccountId = null, fixedEnvelopeId = null, movements = movements, groups = groups,
        accounts = accounts, envelopes = envelopes, members = members, tags = tags, calendar = calendar,
    ).also { it.onEvent(MovementsEvent.Refresh) }

    /** What a step sent to the database. */
    private fun fetchedBy(step: () -> Unit): List<String> {
        fetched.clear()
        step()
        return fetched.toList()
    }

    private fun assertNoReadTwice(reads: List<String>) {
        val twice = reads.groupingBy { it }.eachCount().filterValues { it > 1 }
        assertTrue(twice.isEmpty(), "Read more than once in one load: $twice (all: $reads)")
    }

    @Test
    fun theGroupTabReadsEachThingOnceWithinItsBudget() {
        val reads = fetchedBy { groupTab() }

        assertNoReadTwice(reads)
        assertEquals(GROUP_TAB_BUDGET, reads.toSet(), "The Group tab's reads changed: $reads")
    }

    @Test
    fun everyTabShownAgainWithAWarmCacheAsksNothing() {
        groupTab(); accountsTab(); envelopesTab(); movementsTab()

        val again = fetchedBy { groupTab(); accountsTab(); envelopesTab(); movementsTab() }

        assertEquals(emptyList(), again)
    }

    @Test
    fun theOtherTabsReuseWhatTheGroupTabAlreadyRead() {
        val first = fetchedBy { groupTab() }
        val rest = fetchedBy { accountsTab(); envelopesTab(); movementsTab() }

        assertNoReadTwice(rest)
        val again = rest.filter { it in first }.toSet()
        assertEquals(ASKED_AGAIN_WITH_OTHER_ARGUMENTS, again, "Read again after the Group tab: $again")
    }

    @Test
    fun aNewExpenseReadsTheMoneyAgainButNotTheCatalog() = runTest {
        movementsTab()
        cache.invalidate(setOf(CacheScope.Money))

        val reads = fetchedBy { movementsTab() }

        assertTrue(reads.isNotEmpty(), "A money change must read the movements again")
        assertTrue(reads.none { it in QueryCache.CATALOG }, "A money change read the catalog again: $reads")
    }

    @Test
    fun aChangeToTheCatalogReadsItAgain() = runTest {
        movementsTab()
        cache.invalidate(setOf(CacheScope.Catalog))

        val reads = fetchedBy { movementsTab() }

        assertTrue(reads.isNotEmpty() && reads.all { it in QueryCache.CATALOG }, "Expected only catalog reads: $reads")
    }

    private companion object {
        /**
         * The reads of a cold Group tab, `CachedRepositories.kt` names. Changing it is a decision: say why in the PR.
         * Phase 4 of the redesign dropped `group.envelopeSpending` and `group.periodFlows`: the spending bars and the flows
         * chart left the tab (the Movements report has them), and the "To do" items come from `envelopes.progress`.
         */
        val GROUP_TAB_BUDGET = setOf(
            "today", "accounts", "envelopes", "envelopes.progress",
            "group.outlook", "group.pending", "group.upcoming", "group.shortfalls", "group.freeProjection",
            "group.transferPlan",
        )

        /**
         * Same names, other questions: none now. The Group tab used to ask the calendar ahead for its chart and the due
         * dates of the next days, which Accounts and Envelopes asked again with other arguments for their wide left
         * columns; the chart is the page the card opens and the left columns are gone.
         */
        val ASKED_AGAIN_WITH_OTHER_ARGUMENTS = emptySet<String>()
    }
}
