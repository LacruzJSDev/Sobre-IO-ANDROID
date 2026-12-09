# Envelopes tab

<!-- Behaviour of the code as it is: keep it true. Change it in the same commit as the code it describes. -->

Free to distribute and the envelopes by type, with their progress.

- Envelopes tab (`ui/envelopes`, `EnvelopesViewModel` with the group id as Koin parameter, same shape as Accounts): each time
  the tab shows, `materialize_through_today` runs first (failure ignored) so the period's automatic assignments are made (D-56 in the database: a
  monthly envelope is refilled up to its target and a bills envelope up to what its commitments need, counting what each already
  held; savings add their whole contribution; the app computes none of it), then the
  `envelope_balances` view (colour, icon and `purpose` from `envelopes`, joined by id), the `envelopes_summary(p_group_id)` RPC
  (one row, `EnvelopeSummary`: `unassigned`, `in_envelopes_total`, `due_this_period`, `reserved_later`, `other_assigned`,
  `overspent`, `covered_on`, `covering_income` (the sum of the expected incomes into Unassigned until `covered_on`); never summed or derived in the app), `envelope_progress` (failure ignored: rows just have no bar)
  and the members are read. The first item is the `EnvelopesHero` (`HeroCard`, see "Look and feel" in [architecture](../architecture.md); the whole card opens the Unassigned
  detail): "Free to distribute" and the big `unassigned` figure (`HeroFigure`, "Below zero" chip when negative) and ONE footer line chosen by
  `envelopesHeroLine` (pure): negative and covered "+X of
  expected income covers it on <date>" (`covering_income`, `covered_on`, calendar icon), negative and not covered "No expected
  income covers it" (info icon), positive "Money that is not in any envelope yet", zero "All the money is in envelopes". No rows: the sum that gives the figure
  (`in_envelopes_total`, `due_this_period`, `reserved_later`, `other_assigned`, `overspent`) is the "Where it comes from" card of the Unassigned detail. "Unassigned" has no row. The envelopes follow in
  sections by type
  (`EnvelopePurpose`: Monthly spending, Bills, Savings, Free, ordered by name, empty ones hidden). Each row: `EntityAvatar`
  (colour + envelope icon), name, "Target X a month" (only when it has no bar) and the holder ("Common" or the member) when the
  group has several members, a 6 dp track and ONE muted line of one row, then the balance. The track and line come from
  `EnvelopeProgress` (`domain/model`) and what the track means depends on the type (D-61 in the database; `EnvelopeProgressView`, the
  only place that draws it, with one private `ProgressTrack`): monthly fills `spent_cents / budget_cents` in soft ink with a thin
  vertical mark at `elapsed_fraction` (today), line "X of Y · X/day" (`daily_left_cents`), and when `pace` is `ahead` the fill and
  the line go in the attention colour, "Going fast · X/day left"; bills draw one piece per payment of `payments`, 3 dp apart (overdue attention,
  paid and reserved inflow, later light inflow), line "<name> not registered" for the first overdue one or "Covers <month>"; savings
  draw one piece per period of `contributions` (inflow when something was contributed, grey when not), line "+X in <month> · N months
  saving (Spanish: "aportando")" (or "Nothing contributed in <month>"); free has no track. A balance below zero (state `overspent`) keeps the type's track
  and replaces the line with "Overspent: N" in the negative colour. `pending > 0` adds "· N to review in Group" (muted). Fields a database
  without D-61 does not send are simply missing and nothing is drawn. The app computes none of it.
  Colours come from `LocalMoneyColors` (inflow, negative and `attention`; the first two change in colour-blind mode). `external` is filtered out in the mapper. A collapsed "Archived (N)" section at the end; owner and admin swipe
  Reopen (snackbar with Undo). Owner and admin see the "+" (full-screen envelope form) and swipe Edit and Delete (archive with
  Undo, FZ008 restores the row). Any member swipes "Assign" on live rows: a sheet with an amount and the source as chips
  ("Unassigned" by default, each with its balance), which inserts into `envelope_transfers` (no Undo, overdrawing is allowed).
  Tapping a row opens the envelope detail.
- The tab is always one column. Its former wide-pane blocks ("Payments until <period end>" and "Latest moves between envelopes")
  are gone, with their reads (`upcoming_occurrences` and the latest envelope transfers); the transfers are still managed from the
  detail of an envelope. Tapping the Unassigned row opens its detail, which beside the list is the tab's default page
  (`defaultDetail`: the tab publishes the id of Unassigned through `onUnassignedKnown`).
