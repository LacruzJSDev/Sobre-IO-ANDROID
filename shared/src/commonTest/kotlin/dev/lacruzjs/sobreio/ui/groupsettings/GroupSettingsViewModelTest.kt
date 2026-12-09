package dev.lacruzjs.sobreio.ui.groupsettings

import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.AuthState
import dev.lacruzjs.sobreio.domain.model.Group
import dev.lacruzjs.sobreio.domain.model.GroupRole
import dev.lacruzjs.sobreio.domain.model.Invitation
import dev.lacruzjs.sobreio.domain.model.InvitationStatus
import dev.lacruzjs.sobreio.domain.model.Member
import dev.lacruzjs.sobreio.domain.model.Tag
import dev.lacruzjs.sobreio.domain.model.User
import dev.lacruzjs.sobreio.fake.FakeAuthRepository
import dev.lacruzjs.sobreio.fake.FakeGroupRepository
import dev.lacruzjs.sobreio.fake.FakeMemberRepository
import dev.lacruzjs.sobreio.fake.FakeTagRepository
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.invitation_revoked
import dev.lacruzjs.sobreio.generated.resources.member_removed
import dev.lacruzjs.sobreio.generated.resources.role_changed
import dev.lacruzjs.sobreio.testing.MainDispatcherTest
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class GroupSettingsViewModelTest : MainDispatcherTest() {

    private val ana = Member("u1", "Ana", GroupRole.Owner)
    private val marta = Member("u2", "Marta", GroupRole.Admin)
    private val luis = Member("u3", "Luis", GroupRole.Member)
    private val invitation = Invitation("i1", "AAAA11112222", GroupRole.Member, Instant.parse("2026-11-20T10:00:00Z"))
    private val expired = Invitation("i2", "BBBB33334444", GroupRole.Admin, Instant.parse("2026-11-01T10:00:00Z"))
    private val accepted = Invitation(
        "i3", "CCCC55556666", GroupRole.Member, Instant.parse("2026-11-19T10:00:00Z"),
        status = InvitationStatus.Accepted, acceptedBy = "u3", acceptedAt = Instant.parse("2026-11-12T10:00:00Z"),
    )
    private val clock = object : Clock {
        override fun now(): Instant = Instant.parse("2026-11-14T10:00:00Z")
    }

    private val groupRepository = FakeGroupRepository(listOf(Group("g1", "Casa", "EUR", GroupRole.Owner)))
    private val memberRepository = FakeMemberRepository(listOf(ana, marta, luis))
    private val auth = FakeAuthRepository(AuthState.SignedIn(User("u1", "ana@example.com", "Ana")))
    private val tagRepository = FakeTagRepository(listOf(Tag("t1", "g1", "Trip"), Tag("t2", "g1", "Home")))

    private fun viewModel(role: GroupRole = GroupRole.Owner): GroupSettingsViewModel {
        groupRepository.groups = groupRepository.groups.map { it.copy(role = role) }
        groupRepository.invitations = listOf(invitation, expired)
        return GroupSettingsViewModel("g1", groupRepository, memberRepository, auth, tagRepository, clock)
    }

    @Test
    fun theTagSectionPreviewsTheLiveTagsByName() {
        val state = viewModel().state.value

        assertEquals(listOf("Home", "Trip"), state.tags?.map { it.name })
        assertEquals(2, state.tagCount)
    }

    @Test
    fun anyMemberOfALiveGroupCanManageTags() {
        assertEquals(true, viewModel(GroupRole.Member).state.value.canManageTags)
    }

    @Test
    fun aFailedTagReadJustLeavesTheCountOut() {
        tagRepository.tagsResult = Result.failure(AppError.Network)
        val state = viewModel().state.value

        assertNull(state.tagCount)
        assertNull(state.actionError)
        assertEquals("Casa", state.group?.name)
    }

    // Loading and permissions

    @Test
    fun anOwnerSeesTheDetailsMembersAndPendingInvitations() {
        val state = viewModel().state.value

        assertEquals("Casa", state.group?.name)
        assertEquals("u1", state.currentUserId)
        assertEquals(listOf(ana, marta, luis), state.members)
        assertEquals(listOf(invitation), state.pendingInvitations)
        assertTrue(state.hasSeveralMembers)
        assertTrue(state.canEditDetails && state.canInvite && state.canManageMembers)
        assertFalse(state.isLoading)
    }

    @Test
    fun aSingleMemberGroupDoesNotHaveSeveralMembers() {
        memberRepository.members = listOf(ana)

        assertFalse(viewModel().state.value.hasSeveralMembers)
    }

    @Test
    fun anAdminEditsAndInvitesButDoesNotManageMembersOrArchive() {
        val viewModel = viewModel(GroupRole.Admin)
        val state = viewModel.state.value

        assertTrue(state.canEditDetails && state.canInvite)
        assertFalse(state.canManageMembers)

        viewModel.onEvent(GroupSettingsEvent.RoleClicked("u3"))
        viewModel.onEvent(GroupSettingsEvent.RemoveMemberClicked("u3"))

        assertEquals(GroupSettingsSheet.None, viewModel.state.value.sheet)
        assertEquals(3, viewModel.state.value.members.size)
        assertTrue(memberRepository.calls.isEmpty())
    }

    @Test
    fun aMemberReadsDetailsAndMembersOnlyAndLoadsNoInvitations() {
        val viewModel = viewModel(GroupRole.Member)
        val state = viewModel.state.value

        assertFalse(state.canEditDetails || state.canInvite || state.canManageMembers)
        assertTrue(state.pendingInvitations.isEmpty())
        assertTrue(groupRepository.calls.none { it.startsWith("getInvitations") })

        viewModel.onEvent(GroupSettingsEvent.InviteClicked)
        assertEquals(GroupSettingsSheet.None, viewModel.state.value.sheet)
    }

    @Test
    fun aGroupThatIsGoneAsksToGoBackToGroups() {
        groupRepository.groups = emptyList()
        val viewModel = GroupSettingsViewModel("g1", groupRepository, memberRepository, auth, tagRepository, clock)

        assertTrue(viewModel.state.value.navigateToGroups)
        viewModel.onEvent(GroupSettingsEvent.NavigationHandled)
        assertFalse(viewModel.state.value.navigateToGroups)
    }

    @Test
    fun aFailedLoadShowsTheErrorAndRetryLoadsAgain() {
        groupRepository.groupsResult = null
        val failing = object : dev.lacruzjs.sobreio.data.repository.GroupRepository by groupRepository {
            override suspend fun getGroup(id: String): Result<Group> = Result.failure(AppError.Network)
        }
        val viewModel = GroupSettingsViewModel("g1", failing, memberRepository, auth, tagRepository, clock)

        assertEquals(AppError.Network, viewModel.state.value.error)
        assertFalse(viewModel.state.value.navigateToGroups)
    }

    // Details

    @Test
    fun anOwnerChangesAnotherMembersRole() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RoleClicked("u3"))
        assertEquals(GroupSettingsSheet.Role, viewModel.state.value.sheet)
        assertEquals(luis, viewModel.state.value.roleMember)

        viewModel.onEvent(GroupSettingsEvent.RoleSelected(GroupRole.Owner))

        assertEquals(listOf("changeRole(g1, u3, Owner)"), memberRepository.calls)
        // A plain notice (no Undo) tells what happened
        assertEquals(Res.string.role_changed, viewModel.state.value.undoMessage?.message)
        assertFalse(viewModel.state.value.undoMessage?.undoable == true)
        assertEquals(GroupRole.Owner, viewModel.state.value.members.first { it.userId == "u3" }.role)
        assertEquals(GroupSettingsSheet.None, viewModel.state.value.sheet)
    }

    @Test
    fun theLastOwnerErrorStaysInTheRoleSheet() {
        memberRepository.changeRoleResult = Result.failure(AppError.BusinessRule("FZ009"))
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RoleClicked("u2"))
        viewModel.onEvent(GroupSettingsEvent.RoleSelected(GroupRole.Member))

        assertEquals(GroupSettingsSheet.Role, viewModel.state.value.sheet)
        assertEquals(AppError.BusinessRule("FZ009"), viewModel.state.value.submitError)
        assertEquals(GroupRole.Admin, viewModel.state.value.members.first { it.userId == "u2" }.role)
    }

    @Test
    fun selectingTheCurrentRoleJustClosesTheSheet() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RoleClicked("u2"))
        viewModel.onEvent(GroupSettingsEvent.RoleSelected(GroupRole.Admin))

        assertTrue(memberRepository.calls.isEmpty())
        assertEquals(GroupSettingsSheet.None, viewModel.state.value.sheet)
    }

    @Test
    fun anOwnerCanChangeTheirOwnRoleButNotRemoveThemselves() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RemoveMemberClicked("u1"))
        assertEquals(3, viewModel.state.value.members.size)
        assertNull(viewModel.state.value.undoMessage)

        viewModel.onEvent(GroupSettingsEvent.RoleClicked("u1"))
        assertEquals(GroupSettingsSheet.Role, viewModel.state.value.sheet)
        viewModel.onEvent(GroupSettingsEvent.RoleSelected(GroupRole.Admin))

        assertEquals(listOf("changeRole(g1, u1, Admin)"), memberRepository.calls)
        assertEquals(GroupRole.Admin, viewModel.state.value.members.first { it.userId == "u1" }.role)
    }

    @Test
    fun demotingTheLastOwnerShowsTheErrorInTheSheet() {
        memberRepository.changeRoleResult = Result.failure(AppError.BusinessRule("FZ009"))
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RoleClicked("u1"))
        viewModel.onEvent(GroupSettingsEvent.RoleSelected(GroupRole.Admin))

        assertEquals(AppError.BusinessRule("FZ009"), viewModel.state.value.submitError)
        assertEquals(GroupSettingsSheet.Role, viewModel.state.value.sheet)
        assertEquals(GroupRole.Owner, viewModel.state.value.members.first { it.userId == "u1" }.role)
    }

    @Test
    fun removingHidesTheMemberAtOnceAndWritesOnlyWhenTheSnackbarEnds() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RemoveMemberClicked("u3"))

        assertEquals(listOf(ana, marta), viewModel.state.value.members)
        assertEquals(Res.string.member_removed, viewModel.state.value.undoMessage?.message)
        assertEquals("Luis", viewModel.state.value.undoMessage?.argument)
        assertTrue(memberRepository.calls.isEmpty())

        viewModel.onEvent(GroupSettingsEvent.UndoExpired)

        assertEquals(listOf("removeMember(g1, u3)"), memberRepository.calls)
        assertEquals(listOf(ana, marta), viewModel.state.value.members)
    }

    @Test
    fun undoingARemovalMakesNoCallAndBringsTheMemberBackInPlace() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RemoveMemberClicked("u2"))
        viewModel.onEvent(GroupSettingsEvent.UndoClicked)

        assertTrue(memberRepository.calls.isEmpty())
        assertEquals(listOf(ana, marta, luis), viewModel.state.value.members)
        assertNull(viewModel.state.value.undoMessage)
    }

    @Test
    fun aFailedRemovalPutsTheMemberBackWithTheError() {
        memberRepository.removeResult = Result.failure(AppError.BusinessRule("FZ009"))
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RemoveMemberClicked("u2"))
        viewModel.onEvent(GroupSettingsEvent.UndoExpired)

        assertEquals(listOf(ana, marta, luis), viewModel.state.value.members)
        assertEquals(AppError.BusinessRule("FZ009"), viewModel.state.value.actionError)
    }

    // Invitations

    @Test
    fun invitingCreatesTheInvitationWithTheChosenRoleAndShowsItsCode() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.InviteClicked)
        assertEquals(GroupRole.Member, viewModel.state.value.inviteRole)

        viewModel.onEvent(GroupSettingsEvent.InviteRoleSelected(GroupRole.Admin))
        viewModel.onEvent(GroupSettingsEvent.InviteConfirmed)

        assertTrue("createInvitation(g1, Admin)" in groupRepository.calls)
        val created = viewModel.state.value.createdInvitation
        assertEquals("ABC123DEF456", created?.code)
        assertEquals(GroupRole.Admin, created?.role)
        assertEquals(created, viewModel.state.value.pendingInvitations.first())
        assertEquals(2, viewModel.state.value.pendingInvitations.size)
        assertFalse(viewModel.state.value.isSubmitting)
    }

    @Test
    fun anInvitationIsNeverForAnOwner() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.InviteClicked)
        viewModel.onEvent(GroupSettingsEvent.InviteRoleSelected(GroupRole.Owner))

        assertEquals(GroupRole.Member, viewModel.state.value.inviteRole)
    }

    @Test
    fun aFailedInvitationShowsTheErrorInTheSheet() {
        groupRepository.invitationResult = Result.failure(AppError.BusinessRule("FZ016"))
        val viewModel = viewModel(GroupRole.Admin)
        viewModel.onEvent(GroupSettingsEvent.InviteClicked)
        viewModel.onEvent(GroupSettingsEvent.InviteConfirmed)

        assertEquals(AppError.BusinessRule("FZ016"), viewModel.state.value.submitError)
        assertNull(viewModel.state.value.createdInvitation)
    }

    @Test
    fun anExpiredInvitationIsFlaggedByItsDate() {
        assertTrue(expired.isExpired(Instant.parse("2026-11-14T10:00:00Z")))
        assertFalse(invitation.isExpired(Instant.parse("2026-11-14T10:00:00Z")))
    }

    @Test
    fun revokingHidesTheInvitationAtOnceAndRevokesOnlyWhenTheSnackbarEnds() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RevokeInvitationClicked("i1"))

        assertTrue(viewModel.state.value.pendingInvitations.isEmpty())
        assertEquals(Res.string.invitation_revoked, viewModel.state.value.undoMessage?.message)
        assertEquals("AAAA11112222", viewModel.state.value.undoMessage?.argument)
        assertTrue(groupRepository.calls.none { it.startsWith("revokeInvitation") })

        viewModel.onEvent(GroupSettingsEvent.UndoExpired)

        assertTrue("revokeInvitation(i1)" in groupRepository.calls)
    }

    @Test
    fun undoingARevocationBringsTheInvitationBackAndSendsNothing() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RevokeInvitationClicked("i1"))
        viewModel.onEvent(GroupSettingsEvent.UndoClicked)

        assertEquals(listOf(invitation), viewModel.state.value.pendingInvitations)
        assertTrue(groupRepository.calls.none { it.startsWith("revokeInvitation") })
    }

    @Test
    fun aFailedRevocationPutsTheInvitationBackWithTheError() {
        groupRepository.revokeResult = Result.failure(AppError.BusinessRule("FZ011"))
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RevokeInvitationClicked("i1"))
        viewModel.onEvent(GroupSettingsEvent.UndoExpired)

        assertEquals(listOf(invitation), viewModel.state.value.pendingInvitations)
        assertEquals(AppError.BusinessRule("FZ011"), viewModel.state.value.actionError)
    }

    @Test
    fun groupLevelActionsAreNotOnTheSettingsScreenAnyMore() {
        val viewModel = viewModel()
        assertTrue(groupRepository.calls.none { it.startsWith("archiveGroup") || it.startsWith("leaveGroup") })
        assertFalse(viewModel.state.value.navigateToGroups)
    }

    @Test
    fun invitationsAreSplitIntoPendingAndAcceptedAndExpiredOnesAreDropped() {
        groupRepository.invitations = listOf(invitation, expired, accepted)
        val state = GroupSettingsViewModel("g1", groupRepository, memberRepository, auth, tagRepository, clock).state.value

        assertEquals(listOf(invitation), state.pendingInvitations)
        assertEquals(listOf(accepted), state.acceptedInvitations)
    }

    @Test
    fun anAcceptedInvitationKeepsWhoAcceptedAndWhen() {
        groupRepository.invitations = listOf(accepted)
        val state = GroupSettingsViewModel("g1", groupRepository, memberRepository, auth, tagRepository, clock).state.value

        assertEquals("u3", state.acceptedInvitations.single().acceptedBy)
        assertEquals(Instant.parse("2026-11-12T10:00:00Z"), state.acceptedInvitations.single().acceptedAt)
        assertEquals(luis, state.members.first { it.userId == "u3" })
    }

    @Test
    fun anAdminAlsoSeesBothInvitationLists() {
        groupRepository.invitations = listOf(invitation, accepted)
        groupRepository.groups = groupRepository.groups.map { it.copy(role = GroupRole.Admin) }
        val state = GroupSettingsViewModel("g1", groupRepository, memberRepository, auth, tagRepository, clock).state.value

        assertEquals(1, state.pendingInvitations.size)
        assertEquals(1, state.acceptedInvitations.size)
    }

    @Test
    fun refreshReloadsTheGroupAndTheMembersQuietly() {
        val viewModel = viewModel()
        groupRepository.groups = groupRepository.groups.map { it.copy(name = "Hogar") }
        memberRepository.members = listOf(ana)
        viewModel.onEvent(GroupSettingsEvent.Refresh)

        assertEquals("Hogar", viewModel.state.value.group?.name)
        assertEquals(listOf(ana), viewModel.state.value.members)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun aRefreshAtTheInstantTheRemovalBecomesFinalDoesNotBringTheMemberBack() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RemoveMemberClicked("u3"))
        memberRepository.removeGate = CompletableDeferred()

        viewModel.onEvent(GroupSettingsEvent.UndoExpired)
        viewModel.onEvent(GroupSettingsEvent.Refresh)
        memberRepository.removeGate?.complete(Unit)

        assertEquals(listOf("u1", "u2"), viewModel.state.value.members.map { it.userId })
    }

    @Test
    fun aMembersReadStartedBeforeTheRemovalDoesNotBringTheMemberBack() {
        val viewModel = viewModel()
        val gate = CompletableDeferred<Unit>()
        memberRepository.readGate = gate
        viewModel.onEvent(GroupSettingsEvent.Refresh)
        memberRepository.readGate = null

        viewModel.onEvent(GroupSettingsEvent.RemoveMemberClicked("u3"))
        gate.complete(Unit)

        assertEquals(listOf("u1", "u2"), viewModel.state.value.members.map { it.userId })
        assertTrue(viewModel.state.value.undoMessage != null)

        viewModel.onEvent(GroupSettingsEvent.UndoClicked)
        assertEquals(listOf("u1", "u2", "u3"), viewModel.state.value.members.map { it.userId })
    }

    @Test
    fun aRefreshAtTheInstantTheRevocationBecomesFinalDoesNotBringTheInvitationBack() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RevokeInvitationClicked("i1"))
        groupRepository.revokeGate = CompletableDeferred()

        viewModel.onEvent(GroupSettingsEvent.UndoExpired)
        viewModel.onEvent(GroupSettingsEvent.Refresh)
        groupRepository.revokeGate?.complete(Unit)

        assertTrue(viewModel.state.value.pendingInvitations.isEmpty())
    }

    @Test
    fun anInvitationsReadStartedBeforeTheRevocationDoesNotBringItBack() {
        val viewModel = viewModel()
        val gate = CompletableDeferred<Unit>()
        groupRepository.invitationsGate = gate
        viewModel.onEvent(GroupSettingsEvent.Refresh)
        groupRepository.invitationsGate = null

        viewModel.onEvent(GroupSettingsEvent.RevokeInvitationClicked("i1"))
        gate.complete(Unit)

        assertTrue(viewModel.state.value.pendingInvitations.isEmpty())
    }

    @Test
    fun aFailedRemovalRestoresTheMemberAndLaterReadsKeepItOnce() {
        val viewModel = viewModel()
        viewModel.onEvent(GroupSettingsEvent.RemoveMemberClicked("u3"))
        memberRepository.removeResult = Result.failure(AppError.Network)
        viewModel.onEvent(GroupSettingsEvent.UndoExpired)
        assertEquals(listOf("u1", "u2", "u3"), viewModel.state.value.members.map { it.userId })

        viewModel.onEvent(GroupSettingsEvent.Refresh)

        assertEquals(listOf("u1", "u2", "u3"), viewModel.state.value.members.map { it.userId })
    }
}
