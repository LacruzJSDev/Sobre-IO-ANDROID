# Account detail

<!-- Behaviour of the code as it is: keep it true. Change it in the same commit as the code it describes. -->

One account: balance, chart, what is due until the period ends, movements, bank tools and commitments.

- Account detail (`ui/accountdetail`, route `AccountDetail(groupId, accountId)`, level 2): opened by tapping an account row
  (swipe actions stay). Header with the account avatar and name, the group as a subtitle (`ScreenHeader(subtitle)`) and a
  pencil (owner and admin, `Group.canEdit`) that opens `AccountForm`; the screen reloads each time it is shown. Flat top
  tabs (`PrimaryTabRow`, ink indicator, no divider): Summary and Commitments (see below).
  Summary: balance with kind, holder (several members only) and scope; balance line chart (D-59) from the account's first movement
  (`history_start`) or the chosen range back when that is later (1M/3M/6M/1Y, default 3M), with the dashed projection
  (`account_projection(p_until)`) to the end of the last of the chosen periods ahead (3M/6M/1Y = 3, 6 or 12 periods counting
  the current one, default 3, `period_calendar`) and a dotted line at each period start; both chosen on the zoomed page
  (`ChartRangeChips`, `RangeSelected` / `AheadRangeSelected`); without the calendar the projection stops at the end of the
  period as before; ONE section "Until end of period" (`UntilEndOfPeriodSection`): the next 3 due items (rows, signed for the account), then a
  `StatCard` with the projected end emphasised and, when `shortfall > 0`, the shortfall line with the date of the lowest point
  (`shortfallDate` over the period's rows only); it needs neither a title nor an ⓘ of its own, and is left out when there are no due
  items and no forecast (archived account). The in/out chart by period is gone: the report is in `AccountMovements` (phase 5);
  latest 3 movements (`LATEST_MOVEMENTS`) with the movements icon (`ic_list`) at the right of the section title (pushes `AccountMovements`); "Compare with bank" opens a sheet (`AmountField` plus the "In credit / Debt" chips, `CompareState.bankIsNegative`, default Debt when the
  account balance is negative; debounced `compare_with_bank`, re-run when the sign changes) whose "Adjust to this balance" records an `adjustment` with `create_transaction` and shows an Undo
  snackbar that voids it (`transactions.voided_at`). `AccountDetailRepository` (`data/repository`, DTOs and mappers in
  `data/remote`) wraps `account_forecast`, `account_balance_series`, `account_projection`,
  `upcoming_occurrences` (filtered to the account and signed in `UpcomingDto.toUpcomingFor`, the
  only thing done in the app), the `movements` view, `compare_with_bank` and the two writes; nothing is summed in the app.
  The adjustment's amount in the snackbar is formatted by the screen: `UndoableAction`/`UndoMessage` carry `amountCents`.
- The account and envelope details have "Balance on" (`ui/components/BalanceOnDay`: a
  `DateFormTile` up to the group's today and the `account_balance_at` / `envelope_balance_at` answer as a `MoneyText` Balance).
- Lighter details (plan phase 5.2): a detail shows the essentials and leaves exploring to the zoomed page. Account detail: the
  balance chart has no range chips on the detail (a muted line says to enlarge it); its zoomed page holds the range chips,
  the chart, "Balance on" and every point; the latest movements are 3 (`LATEST_MOVEMENTS`).
