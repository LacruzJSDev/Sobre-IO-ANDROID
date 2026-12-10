package dev.lacruzjs.sobreio.navigation

import androidx.navigation3.runtime.NavKey
import dev.lacruzjs.sobreio.domain.model.MovementFilter
import kotlinx.serialization.Serializable

// Signed-out destinations
@Serializable
data object SignIn : NavKey

@Serializable
data object SignUp : NavKey

@Serializable
data class ConfirmEmail(val email: String) : NavKey

@Serializable
data object PasswordRecovery : NavKey

// Signed-in destinations
/** Root of the signed-in back stack: the user's groups. */
@Serializable
data object Groups : NavKey

/** One group, with its four tabs. Back goes to [Groups]. */
@Serializable
data class Group(val groupId: String) : NavKey

/**
 * The page the Group tab's hero card opens (level 2 of the Group tab, detail pane): the projection of "Free at the end of
 * the period", its table and "Look ahead". On a phone it covers the tab; on a tablet it is what the right side shows by
 * default while the tab has no detail open ([DefaultDetail]). Back goes to [Group].
 */
@Serializable
data class GroupProjection(val groupId: String) : NavKey

/** The page the Accounts tab's hero card opens (detail pane): the total in accounts over time. Back goes to [Group]. */
@Serializable
data class AccountsTotal(val groupId: String) : NavKey

/**
 * The page the Movements tab's hero card opens (detail pane): the report of the list's [filter], in the key so another
 * filter is another page. When the filter changes with the page open the list replaces it (`openDetail`). Back goes to [Group].
 */
@Serializable
data class MovementsReport(val groupId: String, val filter: MovementFilter) : NavKey

/**
 * What a window with two panes shows beside the group's tab while the tab has no detail open: [page] is the page of the
 * tab's card ([GroupProjection], [AccountsTotal], the "Unassigned" [EnvelopeDetail] or [MovementsReport]), or null while
 * the tab has not said yet which one (a skeleton). It is never on the saved back stack: `AppNavigation` adds it to the
 * stack it shows, only when the group is alone on top, so the right side is never empty and back from it is back from the
 * list.
 */
@Serializable
data class DefaultDetail(val groupId: String, val page: NavKey?) : NavKey

/** Details, members and invitations of a group (level 2 of the Group tab). Back goes to [Group]. */
@Serializable
data class GroupSettings(val groupId: String) : NavKey

/** The tags of a group: count of movements, create, edit, merge, delete (level 3 of the Group tab). Opened from the group settings. */
@Serializable
data class Tags(val groupId: String, val startWithCreate: Boolean = false) : NavKey

/**
 * The movements of one tag (level 4, above [Tags]): the Movements list filtered by the tag, with its totals and report
 * (D-54). Opened by tapping a tag.
 */
@Serializable
data class TagMovements(val groupId: String, val tagId: String) : NavKey

/**
 * The due dates waiting for review (level 2 of the Group tab): confirm or skip each one. Opened by the "Review" button of
 * the Group tab's review card; back returns to [Group], which reads its figures again.
 */
@Serializable
data class GroupReview(val groupId: String) : NavKey

/** Create (`groupId` null) or edit a group, as a full screen. Opened from Groups ("+") and the group settings ("Edit"). */
@Serializable
data class GroupForm(val groupId: String?) : NavKey

/**
 * One account (level 2 of the Accounts tab): top tabs Summary and Commitments. Opened by tapping an account row; back goes
 * to [Group]. The pencil opens [AccountForm], and "See all" opens [AccountMovements] above it.
 */
@Serializable
data class AccountDetail(val groupId: String, val accountId: String) : NavKey

/**
 * The movements of one account (level 3 of the Accounts tab), opened by "See all" in the account's detail: the Movements
 * list with the account fixed. Back returns to the [AccountDetail].
 */
@Serializable
data class AccountMovements(val groupId: String, val accountId: String, val tagId: String? = null) : NavKey

/** Create (`accountId` null) or edit an account, as a full screen. Opened from the Accounts tab. */
/** Level 3 of Accounts, full screen: import a bank statement into the account (D-52). */
@Serializable
data class BankImport(val groupId: String, val accountId: String) : NavKey

@Serializable
data class AccountForm(val groupId: String, val accountId: String?) : NavKey

/**
 * Read only detail of one commitment as an account sees it (level 3 of the Accounts tab): resolved due items and
 * versions. Opened by tapping a row of the Commitments tab; the pencil opens [CommitmentForm]; back returns to the detail.
 */
@Serializable
data class CommitmentDetail(val groupId: String, val accountId: String, val commitmentId: String) : NavKey

/**
 * Create (`commitmentId` null) or edit a commitment of one account, as a full screen (level 3 of the Accounts tab).
 * Opened from the Commitments tab of the account's detail; back returns to it, which reloads the list.
 */
@Serializable
data class CommitmentForm(val groupId: String, val accountId: String, val commitmentId: String?) : NavKey

/**
 * Create (`movementId` null) or edit a movement, as a full screen. [source] is the [dev.lacruzjs.sobreio.domain.model.MovementSource]
 * name of the row being edited; [accountId] preselects the account when creating from an account's list. Opened by the "+"
 * of the Movements tab and of an account's movements, and by the Edit swipe action of a row.
 *
 * The `prefill*` fields are optional and only apply when creating: the form opens with that kind ([prefillKind] is an
 * [dev.lacruzjs.sobreio.domain.model.EntryKind] name), source and destination account and amount already chosen (the Group
 * tab's transfer suggestions); "Duplicate" in a movement's detail adds its envelope, notes and tags. The user reviews and
 * saves; nothing is written until then.
 */
@Serializable
data class MovementForm(
    val groupId: String,
    val movementId: String?,
    val source: String?,
    val accountId: String?,
    val prefillKind: String? = null,
    val prefillFromAccountId: String? = null,
    val prefillToAccountId: String? = null,
    val prefillAmountCents: Long? = null,
    val prefillEnvelopeId: String? = null,
    val prefillNotes: String? = null,
    val prefillTagIds: List<String>? = null,
) : NavKey

/**
 * One movement (level 2 of the Movements tab, a detail pane): its figure, data and change history. Opened by tapping a row
 * of the Movements list; ✎ opens [MovementForm]. [source] is the [dev.lacruzjs.sobreio.domain.model.MovementSource] name.
 */
@Serializable
data class MovementDetail(val groupId: String, val movementId: String, val source: String) : NavKey

/**
 * The same screen opened from a list that is already an extra pane (the movements of an account, an envelope or a tag) or
 * from the latest movements of an account or an envelope detail: it opens over them in the extra pane, so the detail it
 * came from stays under it and back returns to it.
 */
@Serializable
data class MovementDetailOver(val groupId: String, val movementId: String, val source: String) : NavKey

/**
 * One envelope (level 2 of the Envelopes tab), also the system "Unassigned" one, which is read only. Opened by tapping an
 * envelope row; back goes to [Group]. Read only below the pencil, which opens [EnvelopeForm]: the icons of its moves and
 * latest movements sections open [EnvelopeTransfersOf] and [EnvelopeMovements] above it, and a funding commitment opens
 * [CommitmentDetail].
 */
@Serializable
data class EnvelopeDetail(val groupId: String, val envelopeId: String) : NavKey

/**
 * The movements of one envelope (level 3 of the Envelopes tab), opened by "See all" in its detail: the Movements list
 * with the envelope fixed. Back returns to the [EnvelopeDetail].
 */
@Serializable
data class EnvelopeMovements(val groupId: String, val envelopeId: String) : NavKey

/**
 * The moves of one envelope (level 3 of the Envelopes tab), opened by the icon of the moves section in its detail: the
 * list of moves limited to the envelope, where they are edited and deleted (the detail only shows
 * the latest). Back returns to the [EnvelopeDetail].
 */
@Serializable
data class EnvelopeTransfersOf(val groupId: String, val envelopeId: String) : NavKey

/**
 * Record (`transferId` null) or edit a move between envelopes, as a full screen, opened by the moves button of the Envelopes tab header
 * (new move) or from [EnvelopeTransfersOf] (a new one there starts with that envelope as the destination, [toEnvelopeId]);
 * back returns there, which reads its list again.
 */
@Serializable
data class EnvelopeTransferForm(val groupId: String, val transferId: String?, val toEnvelopeId: String? = null) : NavKey


/** Create (`envelopeId` null) or edit an envelope, as a full screen. Opened from the Envelopes tab. */
@Serializable
data class EnvelopeForm(val groupId: String, val envelopeId: String?) : NavKey

/** Choose a time zone for [GroupForm]; [current] is the one to show first and highlighted. */
@Serializable
data class TimeZonePicker(val current: String) : NavKey

@Serializable
data object Profile : NavKey

/** Delete the signed-in user's account: what happens to each group and the final button. Opened from [Profile]. */
@Serializable
data object DeleteAccount : NavKey
