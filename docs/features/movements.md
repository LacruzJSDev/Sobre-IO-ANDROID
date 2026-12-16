# Movements

<!-- Behaviour of the code as it is: keep it true. Change it in the same commit as the code it describes. -->

The ledger with filters, search, totals, reports and export.

- Movements (`ui/movements`, `MovementsViewModel(groupId, fixedAccountId: String?, fixedEnvelopeId: String?, initialTagIds)`, the fourth Koin parameter optional: `AccountMovements.tagId` starts the list filtered by a bank import's tag; one screen in three places): the Movements
  tab (account null: the whole ledger) and the level 3 route `AccountMovements(groupId, accountId)` that "See all" in the
  account detail pushes above it (title = account name, subtitle = group, back arrow, no Account chip; back returns to the
  detail). Both show `MovementsPane`; the header is the holder's. Right side of the header: only search (magnifier) and "+"
  (`MovementsHeaderActions`). Search turns the header into a compact `SearchField` pill with autofocus and an X
  (`MovementsSearchHeader`, drawn by `MovementsTabRoute` instead of the shell's header), debounced 300 ms, matching notes
  or an amount ("42,30" or "42.30"). "+" opens the movement form (`NewClicked`, intercepted by the Route; on an account's list it preselects that account). Tapping a row opens the movement's detail (`MovementsEvent.OpenClicked`, intercepted by the Route; [movement-detail](movement-detail.md)): beside the list on a tablet, over it in the level 3 lists. A delete made there reaches this list as `MovementsEvent.DeleteRequested` (the Route claims it from `MovementDeleteHandoff` while resumed) and goes through the same hide-and-Undo as the swipe. Expense and income rows and account transfer rows swipe Edit (`Movement.canEdit`: not adjustments or contribution legs; `EditClicked(id, source)` opens `MovementForm`) and Delete.
  Under the header a horizontally scrolling row of `FilterChipButton`s: Account, Envelope, Type, Dates, Tags, Person (Person
  only with several members, Account hidden on level 3). Idle = soft grey with a chevron; active = ink, the chosen value
  (small avatar for account, envelope, member) and an X that clears it. A chip opens an `EntityPickerSheet` (`FlatBottomSheet`,
  `EntityPickerSheet` rows with a check, search box above 8 options, "All" first; tapping applies and closes); Tags is the only
  multiple choice (`EntityMultiPickerSheet`, "Apply"). Type: Expenses, Income, Transfers, Adjustments, Contributions
  (`MovementType`, sent as `p_kinds` group names). Dates: This period, Previous period (read from `periods`), Last 3 months,
  This year and Custom (`CustomRangeDialog`, a flat `DateRangePicker`); `DatePreset` and `datePresetRange` are pure. Filters
  and search text live in the ViewModel (not saved on disk). The rows always say which filter they answer
  (`MovementsUiState.shownFilter`): between choosing a filter and its first page the list shows the skeleton instead of the
  previous filter's rows (with a cached answer there is no gap), if that page fails it shows the error with Retry, never the
  old rows under the new chip, and load-more waits for it; the previous totals and report are dropped at once and the totals
  card shows only next to its own rows (`rowsMatchFilter`). A new filter's rows start at the top of the list, and it scrolls
  up again when the totals card (narrow pane: the list's first item, read after the rows) appears while at the top. The list is grouped by day (`groupByDay`, pure: "Today · 14 Nov",
  "Yesterday · 13 Nov", then "Fri 12 Nov"), 50 per page with load-more near the end and a progress row, and its own empty
  states (no movements, no results with "Clear filters"). Row (`MovementRow`): the ACCOUNT's avatar (colour + account icon), line 1 the notes or the kind label, cut
  (weight without fill) to leave room for "· <envelope>" next to them, baseline aligned (max 130 dp; "Unassigned" by name too;
  not on an envelope's own list; a transfer shows "To/From <account>" there), line 2 ALWAYS filled (22 dp): the tags as small
  chips with their colour dot (`MovementTags`: up to 3, or 2 and "+N") or a muted "No tags", so rows keep one height; the amount
  on the right (unsigned for a transfer in the group ledger). Swipe: Delete only (`deleteAction`), hidden at once with Undo; the void (`voided_at` on
  `transactions` or `account_transfers`) is written only when the snackbar ends without Undo. The row stays out of every page published (first page, reload, next page) while its delete is not final (`PendingDeletions`), even when a read started before the swipe answers after it. Contribution legs (`group_transfer`)
  swipe Delete only (no Edit): the row hides with an Undo snackbar "Contribution of X deleted in both groups" and, when it ends
  without Undo, `MovementRepository.voidGroupTransfer` reads the leg's `group_transfers` link and calls `void_group_transfer`,
  which voids both legs (the other one lives in the other group's ledger); the database decides who may (only a member of both
  groups sees the link, otherwise FZ016), and a failure brings the row back with the error.
  `MovementRepository` (`search` = `search_movements` from the last row read (`MovementCursor`: date, `created_at` as the
  database's own text, id; plan de rendimiento 2.1), so a row added or voided while scrolling neither repeats nor skips one on
  the next page, asking for one row more than the page, which says whether another page follows without counting the filter (`MovementPage.hasMore`; the count is `search_movements_summary`'s, plan de rendimiento phase 2.3), `voidMovement`, `voidGroupTransfer`)
  and `TagRepository` (live `tags`).
  Nothing is summed or filtered in the app; the DB function shows an account transfer once in the group ledger (D-45).
- Movement reports (plan phase 5.3, D-54 in the DB repo): `MovementRepository.getTotals` (`search_movements_summary`) and
  `getReport` (`search_movements_by_period` + `search_movements_by_envelope`) take the screen's `MovementFilter`
  (`domain/model/MovementReport.kt`). `MovementsViewModel` reads the totals after each first page (secondary: a failure hides
  the card) and the report on `ReportOpened`. `MovementsUiState.showsTotals`: the totals of the current filter are here and the rows match it (always, then). The tab opens
  on "This period" (D2: `MovementsViewModel` reads the group's calendar before the first page and puts `DatePreset.ThisPeriod` on the filter; the list of an
  account, envelope or tag opens without dates). `ui/movements/MovementsTotals.kt`: `TotalsCard` is a `HeroCard` "Net of the period"
  (`movements_totals_net_period`, plain "Net" when the dates are not a period) with the date filter in force at the right (preset name, the range, or "All dates"), the
  net figure and one line "In X · Out Y" (`MovementTotals`); tapping it opens the report page `MovementsReport(groupId, filter)` (`ui/movementsreport/`: the `ReportPage` with the list's
  filters in its key; a `detailPane` route, full screen on a phone). Beside the list the Movements tab's default page is that same
  report, and when the filters change with it open the list replaces it (`openDetail`). In the level 3 lists (account, envelope, tag)
  the card is still a `ZoomableChart` that grows into the report (by period: in/out columns and a `ChartTable`; by envelope: name,
  amount and a bar). `MovementsPane` is always one column: the chips row and the card are the list's first items; there is no filter
  column on a wide pane. The group shell and `FixedFilterMovementsScreen` are `ContentWidth.List` wide. Tapping a tag in Tags
  (any member; editing stays a swipe) opens `TagMovements(groupId, tagId)` (level 4, extra pane): the same pane through
  `TagMovementsRoute`, starting filtered by the tag, so its totals and report are the tag's.
- Export (`ui/export`, D-36): a download icon in the
  Movements tab header opens `ExportHost`'s sheet (`ExportViewModel(groupId)` with `ExportRepository` and `CalendarRepository.getPeriods`: the last 12 `periods`
  as chips, newest chosen); "Export CSV" reads `export_period` and the Route builds the file with `domain/export`'s pure
  `buildExportCsv` (translated header and types, `CsvDialect`: `;` and decimal comma in Spanish, `,` and point otherwise, BOM,
  CRLF) and hands it to `rememberTextFileSaver("text/csv")` (`ui/export`, expect/actual: Android `CreateDocument`, iOS
  `UIDocumentPickerViewController(forExportingURLs)` from a temporary file, the web a download link); not cached.
