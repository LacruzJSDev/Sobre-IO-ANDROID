# Group tab

<!-- Behaviour of the code as it is: keep it true. Change it in the same commit as the code it describes. -->

The group's summary: really free money, what is left to do and the next movements with what to review.

- Group tab (`ui/groupsummary`, `GroupSummaryViewModel(groupId)` with `GroupSummaryRepository`, `AccountDetailRepository`,
  `AccountRepository`, `EnvelopeRepository`; `GroupSummaryPane`): read only, it lists the next due dates, counts the ones to review and opens the review
  screen. Top to bottom: (1) the `HeroCard` (see "Look and feel" in [architecture](../architecture.md); three lines, no chart inside): a row "Free at end of
  period" (D1) and "N days left" / "Last day of the period" (`GroupSummaryUiState.daysLeft`, a display count, plural `group_hero_days_left`), the big
  `free_projected` figure (`HeroFigure`: always white, a "Below zero" chip when negative) and ONE footer line: "+X of expected
  income until <period end>" (`pending_income`, `group_hero_income_until`) or, when there is none, "Will drop to X on <day>" in the
  negative colour (`lowestPoint`: the smallest row of the database within the current period, a selection, in
  `HeroColors.negativeOnContainer`). The whole card is a `ZoomableChart` that opens the zoomed page: the Ahead chips (3M/6M/1Y = 3, 6
  or 12 periods, `AheadRangeSelected`; a range that cannot be read goes back to the previous one, chips and chart, with no error
  over the tab), the `DayLineChart` of `group_free_projection` up to the end of the last of 3 periods (D-59: the current one and two
  more from `period_calendar`, so on the last day of the period the chart is not a single dot; a faint dotted line at each later period
  start; without the calendar it stops at the end of the period, solid up to today and dashed after), a `ChartTable` with the first day and each day the figure
  changes, and "Look ahead" (`LookAheadSection`, moved there from the tab's column). `projectionNote` is gone.
  (2) "To do" (`TodoSection`, `GroupTodoSection.kt`; a `FormSection` with one `SoftTile`, hidden when empty, right under the hero card, tappable
  rows with an icon and a chevron). Built from reads the tab already makes (`envelope_progress`, `account_forecast`, `transfer_plan`,
  the outlook), in this order: (a) a bill payment past its due date and not registered (`envelope_progress.payments` entry in state
  `Overdue`: "<payment> (<envelope>) was due on <day> and is not registered", opens the envelope detail); (b) envelopes in state
  `overspent` (opens the envelope detail); (c) accounts with `account_forecast.shortfall > 0` (date from `account_projection` with
  `shortfallDate`, opens the account detail); (d) `committed_shortfall > 0` (selects the Envelopes tab); (e) a monthly envelope going
  fast (`envelope_progress.pace` ahead, not already overspent: "<envelope> is spending faster than the days go by", muted icon, opens the
  envelope detail). Items (a) to (d) carry the negative-colour warning icon. Under each account warning, one muted line per suggestion of
  `transfer_plan` (`GroupSummaryRepository.getTransferPlan`; `GroupWarning.AccountShortfallOn.hints` as `TransferHint`): "Move N from
  <account> before <date>" plus "· enters the distribution" (donor outside the envelopes, receiver inside) or "· leaves the
  distribution" when it crosses the boundary (`BoundaryCrossing`), or "No other account can cover N" when the plan row has no source;
  each coverable line has a compact "Transfer" button (members who may record) that sends `TransferClicked`, which the Route turns
  into `MovementForm` with `prefillKind = Transfer`, from, to and amount (`MovementPrefill`, date = today); the user reviews and
  saves, nothing is written from the tab. A failed plan read just leaves the suggestions out.
  (3) "Next 30 days" (`NextMovementsSection`, a `FormSection` with one `SoftTile`; the title carries `NEXT_DUE_WINDOW_DAYS`): the first 4
  (`MAX_NEXT_MOVEMENTS`) rows of
  `upcoming_occurrences` from tomorrow to today + 30 days (`NEXT_DUE_WINDOW_DAYS`, past the period end on purpose, so the list is
  never empty only because the period ends), soonest first, without the receiving half of a contribution; each row a kind-icon avatar
  in ink, name, weekday and day muted and `MoneyText` Flow signed by `DueOccurrence.signedCents`; "Nothing due in the next 30 days"
  when empty. Read only. The icon at the right of the title
  (`IconActionButton` `ic_list`, 24 dp) opens `GroupReview(groupId)`; its `badge` draws the count of due dates to review in a primary
  circle (hidden at 0; label "Review: N to review", or "Review and record early"). N counts `pending_occurrences` without the
  receiving half of a contribution (`group_transfer_in`, the contributor registers it, FZ018). The Group tab icon carries a `BadgedBox` ink badge with the same count (hidden at 0, label "N to review"); `GroupRoute` refreshes it when the
  shell is shown, when the tab is selected and when coming back from the review.
  Where the period's money went and the in and out by period are not on this tab any more (phase 4 of the redesign: the Movements
  report has them, and the tab's reads `envelope_periods` and `group_period_flows` are gone). The secondary reads (projection, next
  movements, to-do items) fail alone: the section is left out, never the tab (a projection that fails on a refresh keeps the last
  chart drawn). Everything comes from the database; the app only signs, joins names, picks rows and sorts.
  All reads go out at once and the tab paints when they are in (no second step below the fold any more).
- The page `GroupProjection(groupId)` (`ui/groupprojection/`; opened by tapping the hero card, full screen on a phone, and the Group
  tab's default page beside the list) holds the projection chart with its Ahead chips and a
  "Look ahead" section (`group_outlook(p_until)`, `GroupSummaryRepository.getOutlookUntil`: free today, the database figures that
  explain it when above 0 (`committed_shortfall`, `pending_targets` "Envelope targets of the next periods" when the day is past the
  period end, `pending_out`, `pending_income`), and "Free on <day>" emphasised).
