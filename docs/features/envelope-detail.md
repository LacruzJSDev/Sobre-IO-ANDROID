# Envelope detail

<!-- Behaviour of the code as it is: keep it true. Change it in the same commit as the code it describes. -->

One envelope: available, this period, what it sets aside or leaves free (by type), chart, payments, moves and movements.

- Envelope detail (`ui/envelopedetail`, route `EnvelopeDetail(groupId, envelopeId)`, level 2; Koin params by position): opened by
  tapping any Envelopes row, "Unassigned" and archived ones included (read only: no pencil, no commitments, name from
  resources, inbox icon; the outlook is skipped for them too). `ScreenHeader` with the avatar, name, group subtitle and a
  pencil (`canEditEnvelope`: owner or admin of a live group, live envelope, not Unassigned) that opens `EnvelopeForm`; the screen
  reloads each time it is shown. One scroll: "Available" (`MoneyText` Balance, headline; under it the envelope type, holder with several
  members, "Target X a month", and the same track and line as the Envelopes list: `EnvelopeProgressView` over `envelope_progress` from the cached
  `EnvelopeRepository.getProgress`, failure ignored, none for Unassigned and archived envelopes, no second bar); for Unassigned, instead of the period tile and the chart (always 0, and "left" repeated the figure), a "Where it comes from" `StatCard` from the cached `envelopes_summary` (`EnvelopeDetailUiState.summary`: "In your accounts", minus "Payments this period", "Set aside for later" and "Rest of the envelopes", plus "Envelopes below zero"; no result row, it is the figure under "Available"; display signs only); "This period" tile from the `envelope_periods` row that holds the group's today (brought
  forward Balance, assigned Flow, movements Flow; no total row, what is left is the figure under "Available"). What follows depends on the
  type (`EnvelopePurpose`, phase 5): monthly and free envelopes show no "Really free" card and no chart (their track and period tile say it
  all; "Balance on" then sits on the detail itself); bills and savings keep "Really free" from `envelope_outlook_current`, which on bills
  is called "Set aside for later" (`envelope_detail_section_later`, also its "until" form)
  (committed Flow negative, free Balance, and when `shortfall > 0` a line in `LocalMoneyColors.negative`); `GroupedColumnChart`
  of the last 6 periods for bills (`EnvelopePeriod.chartColumns()`: assigned and spent, each clamped at 0 because a column cannot be
  negative, a display choice and not a balance) and, for savings, the same chart with ONE series: the balance each period closed with
  (`closingCents`, also clamped at 0 for drawing); bills: "<Month> payments" (`PaymentsSection`, from `envelope_progress.payments`:
  one row per payment of the period with a dot and a label in the track's colours, overdue orange, paid and reserved green, later
  pale; a payment opens the funding commitment with its `commitment_id` (never matched by name: two commitments of one envelope may share one; without an id the row opens nothing); with no payments it falls back to the old list); "Commitments that fund it" (`EnvelopeDetailRepository.getFundingCommitments`
  lists the live commitments with a funded version pointing here, `CommitmentRepository.getFundingStatus` keeps only those
  that reserve money for this envelope now; rows tap to `CommitmentDetail(groupId, accountId, commitmentId)`); "Moves between
  envelopes": the 3 newest live `envelope_transfers` of the envelope (`LATEST_TRANSFERS`; origin label, "From/To <envelope>" and
  the day in the group time zone, signed `MoneyText` Flow), READ ONLY, with the swap icon (`Icons.Filled.SwapHoriz`) at the
  right of the section title opening `EnvelopeTransfersOf(groupId, envelopeId)`, the only place where they are edited and
  deleted; The moves come before the latest movements (D3). The 3 latest movements (`LATEST_MOVEMENTS`, `MovementRepository.search` with the envelope filter) with the movements icon
  (`ic_list`) at the right of the title opening `EnvelopeMovements`. Nothing is edited or deleted in the detail itself, so it
  has no swipes, no Undo and no "See all" button. `EnvelopeDetailRepository`
  (`data/repository`, DTOs and mappers in `data/remote`, `FakeEnvelopeDetailRepository` in tests) reads `envelope_balances`,
  `envelope_periods`, `envelope_outlook_current` and `envelope_transfers`; the app only signs the moves for this envelope.
- The movements icon of an envelope's detail pushes `EnvelopeMovements(groupId, envelopeId)` (level 3) above the detail: the same
  `MovementsViewModel` and `MovementsPane` with `fixedEnvelopeId` (Koin params `groupId, fixedAccountId, fixedEnvelopeId`; the
  Envelope chip is hidden and the rows show their account instead), through the shared `FixedFilterMovementsScreen` that
  `AccountMovementsScreen` also uses. Back returns to the detail.
- The account and envelope details have "Balance on" (`ui/components/BalanceOnDay`: a
  `DateFormTile` up to the group's today and the `account_balance_at` / `envelope_balance_at` answer as a `MoneyText` Balance).
- "Look until": the envelope detail's "Really free" `StatCard` takes a `DateFormTile` (clearable, back to the period end) that
  reads `envelope_outlook(p_until)` (`EnvelopeDetailRepository.getOutlookUntil`).
- Lighter details (plan phase 5.2): a detail shows the essentials and leaves exploring to the zoomed page. Envelope detail: the "Really free"
  card is tappable (`ZoomableOutlook`, a muted line says so) and grows into a page with the card, "Look until" and "Balance on";
  without an outlook (Unassigned, archived) "Balance on" stays on the detail; the latest moves and movements are 3 each.
