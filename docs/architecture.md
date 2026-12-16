# Architecture

<!-- Behaviour of the code as it is: keep it true. Change it in the same commit as the code it describes. -->

What every screen relies on. The screens themselves are described in `docs/features/`.

## Navigation and back stack

- Signed-in back stack: `[Group(last)]` when `LastGroupStore` holds a group for this user, else `[Groups]`
  (`initialBackStack`, a synchronous read before the first frame, so no flash and no animation). A group is a root, not a
  page above Groups: its header has a menu button (`MenuButton`, three lines), never a back arrow, and system back or the
  back gesture never lead to Groups (back from the root leaves the app). Groups is a root too, with no back arrow: the menu
  button and a group that is gone replace the stack with `[Groups]` (`showOnlyGroups`), and picking or creating a group
  replaces it with that group (`openGroup`). Groups stays a screen of its own so a wide layout can show it as a pane. `GroupViewModel`
  stores the group as last once it loads, and clears it (then shows only Groups) when it does not load because it is
  gone or the user is no longer a member (`AppError.NotFound`). The store is `SettingsLastGroupStore` on
  `multiplatform-settings-no-arg` 1.3.0, one key per user id. `kotlinx-datetime` 0.8.0 gives the device time zone that
  `SupabaseGroupRepository.createGroup` sends to `create_group`.
- Transitions (decided 2026-12): the same on every platform, our own (`navigation/NavTransitions.kt`), passed to both
  `NavDisplay`s (`AppNavigation`, `AuthNavigation`) as `transitionSpec`, `popTransitionSpec` and `predictivePopTransitionSpec`.
  The library's defaults differed per platform (a 700 ms cross-fade on Android, a slide on iOS, nothing on the web). Forward:
  the new screen slides in from the end side (the right) over the old one, which drifts a quarter of the way under a veil;
  back: the reverse, the screen on top leaves to the right. 500 ms on the iOS navigation curve. The back gesture (iOS edge
  swipe, Android predictive back) seeks the back animation with the finger (linear curve; NavDisplay finishes or reverses it
  when the finger lifts); the page moves away from the edge the swipe started at. Groups keeps its back-like arrival
  (`NavDisplay.transitionSpec` metadata running `NavTransitions.pop`). NavDisplay picks pop or push by comparing the SHOWN
  stacks (`isPop`: same root and the new one a prefix of the old), so a change that should animate back must shrink the shown
  stack, never swap its top (see `withDefaultDetail`). Panes inside the list-detail scene never animate.

## Adaptive layout

- Adaptive layout (tablet and foldable): `AppNavigation` passes `sceneStrategies = listOf(AdaptiveListDetail(directive, listWidth),
  SinglePaneSceneStrategy())` to `NavDisplay`, with `directive = calculatePaneScaffoldDirectiveWithTwoPanesOnMediumWidth(currentWindowAdaptiveInfoV2())` capped at two horizontal partitions (V2 would allow a third from 1200 dp)
  (`adaptive-layout` 1.3, experimental opt-in). `AdaptiveListDetail` (`navigation/AdaptiveListDetail.kt`) is our own scene on
  `ListDetailPaneScaffold`, not the library's `ListDetailSceneStrategy` (dropped: a lone list kept an empty detail pane, and
  switching to a single-pane scene to avoid it made NavDisplay cross-fade and reload the list on every close). It is ONE scene
  per root (key = the list entry, so a group and Groups still animate apart, and its metadata is the list entry's, so Groups keeps
  its back-like arrival): a list alone is laid out with one partition (full width), a detail narrows it. Panes never animate (decided 2026-12): they appear in place, on navigation and when the window
  changes size. System back from a detail pops it (`previousEntries` = the stack minus the top, so back from a detail never leaves the app).
  On a phone (one partition) it gives no scene. Entry metadata (ours, same file): `listPaneWithDefault` for `Group` (see "The right side is
  never empty"), `listPane` for `Groups` (which also keeps its back-animation `transitionSpec`, combined with `+`); `detailPane` for
  `AccountDetail`, `EnvelopeDetail`, `GroupSettings`, `GroupReview`, `Profile` and the three card pages
  (`GroupProjection`, `AccountsTotal`, `MovementsReport`) and `MovementDetail`; `defaultDetailPane` for `DefaultDetail`; `extraPane` for `CommitmentDetail`, `MovementDetailOver`,
  `AccountMovements`, `EnvelopeMovements`, `EnvelopeTransfersOf` and `Tags`. Forms, `TimeZonePicker`, `DeleteAccount` and `BankImport`
  have no pane metadata (full-screen scenes). Beside a detail the list is rail + 400 dp in an expanded window and 45 % of a medium one, never under rail + 280 dp
  (`listWidth`, `ListPaneWidth`), plus the display cutout at the window's start; the detail takes the rest, its content held to `ContentWidth.List` and centred.
  **The right side is never empty (D-card pages).** With two partitions the group's right side always shows a page: the one of the
  selected tab's card (Group: `GroupProjection`, Accounts: `AccountsTotal`, Envelopes: the detail of "Unassigned", Movements:
  `MovementsReport` of the list's filter). `NavDisplay` receives `backStack.withDefaultDetail(defaultDetail(...))`
  (`InitialBackStack.kt`): a `DefaultDetail(groupId, page)` joins the SHOWN stack right above `Group` when two panes fit and no
  pane detail is open above the group: on top when the group is alone, UNDER the full-screen entries when a form or picker is open
  over it (`[Group, DefaultDetail, MovementForm]`). Kept under them, closing the form is a plain pop for NavDisplay (appended
  only on a lone group, the shown stack went `[Group, Form]` → `[Group, DefaultDetail]`, same size and diverging, and the close
  animated as a forward move, the form leaving to the left), the back swipe previews the group with its page, and the page is
  not built again when the form closes. It is never in the saved back stack, so a detail opened on top replaces it, closing the detail brings it
  back, a tab change (`closeDetails()`) switches it to the new tab's page, and back from it does what back does from the list
  (the scene gives it no `previousEntries` and no back gesture; its page shows no back arrow). Its page (null while the tab does
  not know it yet: a skeleton) comes from `GroupTabState` (`ui/group/GroupTabState.kt`), hoisted in `AppNavigation`: the selected tab
  (saved), the Unassigned envelope's id and the Movements filter, both published by the tabs. Groups has no default page and stays in
  one centred column. On a phone the same cards push their page full screen (`openCardPage`); on a tablet tapping the card closes
  the detail that covers it. When the Movements list's filters change with its report open, the report is replaced
  (`openDetail(MovementsReport(...))`), never stacked. The movement lists of level 3 (account, envelope, tag) keep the report as a
  zoom over their card (`TotalsCard(onOpenReport = null)`).
  **Insets and rotation (2026-12).** Screens pad themselves by the window's horizontal `safeDrawing` insets, so each pane consumes
  the side another visible pane sits on (`Pane` in `AdaptiveListDetail`); otherwise the detail was pushed in from the list's edge by the
  cutout that is only at the window's start, which showed as an empty band. The group's sections are a bottom bar only in a
  compact-width window with a height of 480 dp or more (a phone in portrait); any other window, a phone in landscape included, gets the
  rail at the left edge (`layoutType` set in `GroupScreen`), and the page beside the rail consumes the start inset the rail already pads.
  `MainActivity` declares `configChanges` (orientation, screen size and layout, keyboard, density), so rotating does not recreate the
  activity: no reload and no requests. Dark mode and language still recreate it (`enableEdgeToEdge` and the resources read them at creation).
  Window classes: compact < 600 dp, medium 600-840, expanded >= 840. Two panes from medium (a tablet in portrait, an open foldable; the directive keeps them off a
  vertical hinge), so only phones keep one pane, and the back stack rules do not change. `MutableList<NavKey>.openDetail(key)` (next to
  `openGroup` in `InitialBackStack.kt`, unit tested; `NavKey.isPaneDetail()` lists the pane keys) replaces any detail or extra
  pane on top instead of stacking, and is what the Group route's open-account/envelope/settings/review and Groups' profile use.
  `closeDetails()` (same file, unit tested) leaves the list alone: every tab change of the group shell (the tab bar, the
  Commitments warning and "See all envelopes") goes through `selectTab` in `GroupRoute`, which calls it through `onCloseDetails`,
  so a detail never stays beside a tab it does not belong to.
  A screen never splits (decided 2026-12, replacing the two-column layout): every screen is its one-column (phone) version, held
  to `ContentWidth.List` and centred at any width (`ui/components/ContentWidth.kt`: `Form` 640, `List` 720,
  `Modifier.contentMaxWidth(max)`, which centres and caps while the `Surface` keeps the full width; `SingleColumnLayout` in
  `ui/components/SingleColumnLayout.kt` is the scrolling column of the detail screens). Wide windows get more screens beside each
  other (list and detail), never more columns inside one. The top bars of the list and the detail share the same height and the
  title line, so they read as one row split at the panel edge. `FlatBottomSheet` sets `sheetMaxWidth` to 640 dp.

## Keyboard

- One place decides each keyboard rule (2026-12, after the iPad reports):
  - Arrival: `FocusOnArrival(focusRequester)` (`ui/components/EntryTransition.kt`) gives the focus once the entry's enter
    transition has settled. Asking at once (the movement form's amount, the Movements search, the time zone picker) opened
    the keyboard for a field still sliding in; iPadOS then showed the decimal pad as a small floating panel whose arrow
    pointed at the right edge, over Account and Envelope.
  - The transition comes from `LocalEntryTransition`, which `rememberEntryTransitionDecorator()` (`navigation/`) provides
    to every entry of both `NavDisplay`s from NavDisplay's own `LocalNavAnimatedContentScope` (that one throws outside a
    NavDisplay, so screens never read it; previews and tests get null, "shown and settled").
  - Leaving: `isEntryLeaving()` is true as soon as the entry's exit starts, by any path (Save, X, system back, the iOS edge
    swipe or Android's predictive back while the finger is down; a cancelled gesture makes it false again).
    `FormScaffold` and `AuthScaffold` call `rememberKeyboardClosedOnLeave()`, which closes the keyboard then, and pad the
    column with `imePaddingUnlessLeaving(leaving)`, `imePadding()` until the exit starts and the padding of that moment,
    fixed, during it. Before, nobody closed the keyboard: it went away only when the field left the composition at the end
    of the slide ("screen first, keyboard after" on iPhone), and the column followed the keyboard's frames while sliding
    (stutter on iOS, Xcode logging "Conversion error!" for the keyboard frame). Save also closes the keyboard as it is tapped.
  - Amounts: `amountKeyboardOptions(imeAction)` (expect/actual in `ui/components/AmountKeyboard*.kt`): the decimal pad
    (`KeyboardType.Decimal`) on Android, iPhone and the web; on an iPad the docked numbers-and-punctuation keyboard
    (`PlatformImeOptions { keyboardType(UIKeyboardTypeNumbersAndPunctuation) }`, which Compose iOS reads before the
    common type). Since iPadOS 26 the decimal pad shows as a floating popover; tapping outside it dismisses the popover
    inside UIKit without Compose knowing, so the field stays focused (`IsEditing`) and the next tap only asks the input
    view, still first responder, to become it again: no keyboard until another field is tapped (reproduced on the iPad
    simulator). The docked keyboard has no popover, and its own hide key leaves the field reopenable. No word suggestions
    (`autoCorrectEnabled = false`). Whatever the keyboard, `amountCharacters` lets in only digits and ',' '.'.


- `AppConfig` is generated by `:shared:generateAppConfig` from `local.properties` (replaces Android's `BuildConfig`). It
  holds two `SupabaseConnection`s (url, iOS and browser url, publishable key, Google web client id) and the app version:
  `DEVELOPMENT` from the `DEV_…` keys and `PRODUCTION` from the `PROD_…` keys. Each set is taken whole: with any key of its
  prefix an environment ignores the unprefixed keys; with none it reads them (`SUPABASE_URL`, …, the single set used
  until 2026-12), so an older `local.properties` gives both environments the same values. A missing URL is
  `http://10.0.2.2:54321`, the iOS one that URL with `127.0.0.1`. When `DEVELOPMENT` points to anything but the local
  stack the task prints a `w:` line (the URL only, never the key).
- Which connection the app uses (decided 2026-12-10): where it runs, not the build type. The author runs debug builds on
  their own iPhone, iPad and phone against production, and only emulators and simulators use the local stack (the
  first version chose by build type and cut those devices off). At start-up `initKoin(debugBuild, production)` binds the chosen `SupabaseConnection` (read by
  `buildSupabaseClient`, `platformSupabaseUrl` and the Google button of `SignInRoute`).
  - Android: `!isEmulator()` in `SobreioApplication` (goldfish or ranchu hardware, the SDK's generic images), whatever
    the build type; the baseline profile and benchmark builds run on an emulator, so they stay on the local stack with the
    demo data. Debug's launcher name is "Sobre-IO Dev" (`app/src/debug/res/values`);
    `DEBUG_APPLICATION_ID_SUFFIX` (optional) gives it its own package, which needs its own Google Android OAuth client
    (and its preferences file is then `<package>_preferences.xml`, which the backup rules below do not name: debug only).
  - iOS: `!isSimulator()` in `IosKoin.kt` (the simulator sets `SIMULATOR_DEVICE_NAME` in every app's environment), whatever
    the Xcode configuration: Run on the simulator uses development, Run or Archive on an iPhone or iPad production.
    `Platform.isDebugBinary` only turns on the request log.
  - Web: one Kotlin compilation feeds both bundles, so the choice is made by webpack: `webpack.config.d/sobreio-environment.js`
    defines `SOBREIO_PRODUCTION` as `config.mode === 'production'` and `Main.kt` reads it through `js()`. True for
    `wasmJsBrowserDistribution` (the published app; `web-release.yml` writes the repository variables as `PROD_…`),
    false for `wasmJsBrowserDevelopmentRun`.
  - Every binary carries both connections; both keys are publishable, public by design.
- Debug builds of the Android app allow cleartext HTTP only to `10.0.2.2`, `localhost` and `127.0.0.1`
  (`app/src/debug/res/xml/network_security_config.xml`); release builds are HTTPS only. The iOS app allows local
  networking (`NSAllowsLocalNetworking`).
- Android backup: the default SharedPreferences file (`dev.lacruzjs.sobreio_preferences.xml`) holds the Supabase session
  next to our own stores (supabase-kt and multiplatform-settings both use `Settings()`), so `data_extraction_rules.xml`
  (cloud backup and device transfer) and `backup_rules.xml` (Android 11 and older) leave it out: a restored or
  transferred app starts signed out instead of sharing a refresh token that Supabase rotates. A new store that should
  survive a restore needs its own `Settings` file.

## Data loading

- Data loading (decided 2026-11-18): `data/cache/QueryCache` keeps the last answer of every read in memory (key = read name
  and arguments, `QueryKey`). A value is fresh for 30 s (`QueryCache.DEFAULT_MAX_AGE`); two screens reading one key share
  one request; failures are never stored; no disk (offline is out of scope). Every repository a screen reads is wrapped in
  `data/cache/CachedRepositories.kt` (`Cached<Thing>Repository(remote, cache)`, reads go through `cache.get`, writes are
  delegated with `by remote`). Writes never invalidate by hand: `cacheInvalidationPlugin` on the Supabase HTTP client sees
  every request and `cacheEffectOf` (pure, tested) decides: GET/HEAD and the RPCs in `READ_ONLY_RPCS` change nothing,
  writes to the ledger (`MONEY_ONLY_RPCS`, `MONEY_ONLY_TABLES`) invalidate `CacheScope.Money`, any other request
  invalidates every scope (values stay to be painted, the next read asks again), and sign-in/sign-out requests clear it
  (a token refresh does not). Each key's scope follows its name: the catalog (`QueryCache.CATALOG`) is
  `CacheScope.Catalog`, everything else `Money`; a write not in the money lists reaches both, so forgetting one only
  costs a read. `materialize_through_today` is cached as a read for 30 s. ViewModels load
  with `ui/loading/revalidate(onRefreshing) { read() }`: `read` runs first against the cache only (`CacheOnlyPass`, no
  network, no suspension when all is cached, so starting it from `init` fills the state before the first frame) and then,
  if anything was missing or stale, against the database with `isRefreshing = true`. A read that finds cached data
  inconsistent (an id missing from a stale list) calls `stopIfCachePass()` before reporting NotFound. UI contract: the first
  load with nothing to show is a skeleton (`ListSkeleton`, `DetailSkeleton`, `FormSkeleton` in `ui/components/Skeleton.kt`),
  never a spinner on a blank page; a refresh keeps the content and shows `RefreshBar` (2 dp ink line drawn over the header's
  bottom edge by `ScreenHeader(isRefreshing)` / `MovementsSearchHeader(isRefreshing)`, so it never moves the content; hidden
  for refreshes under 250 ms); a failed refresh keeps the content and reports `actionError`. The group shell shows the bar
  of the tab on screen. Spinners remain only inside buttons, "load more" rows and the bank import's file step.
- Debug request log (2026-12-07, `data/debug/`, phase 0 of `docs/plan-rendimiento.md`): debug builds only (Android
  `BuildConfig.DEBUG`, iOS `Platform.isDebugBinary`, the web on `localhost`; `initKoin(debugBuild)` binds `RequestLog`,
  otherwise `RequestObserver.None`). `requestLogPlugin` on the Supabase HTTP client writes one line per request (duration,
  status or `ERR` / `CANCEL`, `rpc x` / `GET table` / `auth x` / `function x`, size); `QueryCache` reports how it answered
  each read (fresh, shared, painted stale, missing, fetched); `AppNavigation` and the group shell report the screen on top
  while composing, before its ViewModel exists. After 1 s without activity, or when the screen changes, one summary line
  gives that burst's cost: `── Group · Movements: 9 requests in 442 ms, 21.3 KB, slowest …, 1 cancelled; cache …`. Only
  names are written, never ids, filters or answers. Every line starts with `[sobreio.req]` on stdout (logcat `System.out`,
  the Xcode console, the browser console).
- Fewer round trips (2026-12-07, phase 1 of `docs/plan-rendimiento.md`): a screen is asked to load more than once
  without new data (its ViewModel from `init`, its Route when shown, the group shell on a tab), and cancelling the
  running load threw away requests already on their way. `ScreenLoad.start` keeps a running load unless `DataVersion`
  (bumped by `QueryCache` on every invalidation and clear) moved since it began. Independent reads of one load run at
  once; only what needs another answer waits for it (Envelopes materializes first). The group's catalog
  (`QueryCache.CATALOG`: groups, group, members, tags, legal texts, help link) is fresh for 5 min instead of 30 s, and a
  write or realtime notice of the ledger leaves it fresh; one that touches the catalog invalidates it at once.
- Request budgets: `RequestBudgetTest` (commonTest, `ui/`) wires the real Group, Accounts, Envelopes and Movements
  ViewModels to the real `Cached*Repository` classes over fakes, with a `QueryCache` whose observer records every
  `Fetched` key. It pins the cold Group tab's reads (`GROUP_TAB_BUDGET`, 13 keys), checks that no load reads a key
  twice, that the other tabs reuse what the Group tab read (only `periodCalendar` and `group.upcoming` are asked again,
  with other arguments), that a warm cache sends nothing and that a money change reads no catalog.
  `GroupViewModel` preloads members and tags 2 s after the group loads (`PRELOAD_DELAY`, after the Group tab's own
  reads), so the movement form, the filters and Movements find them in memory. Accounts and envelopes stay at 30 s (their rows carry
  balances), and so do today's date and the current period (midnight changes them).
- Every RPC that only reads is in `READ_ONLY_RPCS` (`data/cache/CacheInvalidation.kt`), among them the ones behind a balance
  on a day, an outlook until a day, the export and the pending match (`account_balance_at`, `envelope_balance_at`,
  `envelope_outlook`, `group_outlook`, `export_period`, `match_pending`): calling them invalidates nothing.

## Calendar

- Calendar (phase 6, part B): `data/repository/CalendarRepository` (`SupabaseCalendarRepository`, cached as `CachedCalendarRepository`)
  is the only way to the group's dates: `getToday` (`group_today`), `getCurrentPeriod` (`current_period`), `getDateContext` (today,
  current period and the previous `periods` row, for the Movements date presets) and `getPeriods(limit)` (newest `periods` rows,
  for Export). Models in `domain/model/Calendar.kt` (`PeriodRange`, `GroupPeriod`, `DateContext`). Every ViewModel that needs
  "today" or a period takes it as `calendar`; tests use `FakeCalendarRepository` (today 14 Nov 2026, period November).

## Realtime

- Realtime (plan phase 2, D-55 in the DB repo): `buildSupabaseClient` installs `Realtime`. `data/realtime/GroupChangeFeed`
  (`SupabaseGroupChangeFeed`): `follow(groupId)` joins the private channel `group:<id>` and listens to its `change` broadcasts
  (the database sends one per group, scope and transaction, with no data but `scope`: `money` or `catalog`); notices are
  debounced 500 ms with their scopes joined (`scopesOfNotice`: `money` reaches `CacheScope.Money`, anything else or no
  scope reaches everything), then `QueryCache.invalidate(scopes)` and an emission of `remoteChanges`; after a reconnection (a second SUBSCRIBED) everything is read again; a failure retries every
  5 s and the channel is removed when collection stops. `GroupViewModel` keeps `follow` collected while the group's entry is in
  the back stack (so it keeps listening under a detail) and reads the group again on each notice. Routes place
  `ui/realtime/RefreshOnRemoteChange(paused) { Refresh }`: while the screen is on display a notice sends its Refresh, and
  `paused` (an Undo snackbar waiting) holds it until the snackbar ends, so a reload never takes the snackbar away. What a screen hides while a delete waits is held in a `PendingDeletions` (`ui/undo`) that filters every list it publishes, so a notice's reload, a read already in flight or a cache paint cannot bring the row back before the write is final. Used by the
  group shell (the Group tab and the tab on display), account detail (and its Commitments tab), envelope and commitment details,
  review, group settings and the account, envelope and tag movement lists. Checked on an emulator against the local stack: a
  movement inserted elsewhere showed within 3 s.

## Errors

- `data/remote/ErrorMapper.kt` maps `FZ0xx` codes, network failures and anything else to `AppError`; `ui/error/ErrorMessages.kt`
  maps `AppError` to string resources.

### Error reports (D-62)

What the app could not handle is reported to the project's own database, never to a third-party service
(`report_client_errors`, table `client_errors`, decision D-62 in Sobre-IO-DB). Code in `data/errors/`.

- **What is reported.** A crash (`crash`: an exception nothing caught) and an unexpected failure (`unexpected`: whatever
  `ErrorMapper.toAppError` or `asAppError` turns into `AppError.Unknown`). Network losses, business rules (FZ codes),
  validation and cancelled coroutines are expected and never reported.
- **What a report holds.** Built by `ErrorReportSanitizer`: the exception type, its code (SQLSTATE, Auth code or HTTP
  status), a message without URLs, headers, tokens, e-mails, ids or numbers (a Supabase error keeps only its short `error`
  text), the stack with the types of its causes but not their messages, and the app's first frame, which with the type and
  code makes the fingerprint that groups one bug. Plus the screen (the navigation key's class name, never its arguments)
  and the last 30 screens, the group on screen, platform, app and OS version, device model, language and one id per
  launch. Never money, names, notes or search text.
- **Where it waits.** `ErrorReporter` (a global object: `ErrorMapper` and the crash handlers call it) writes the queue to
  the device at once (`platformErrorReportStorage`: SharedPreferences with `commit()` on Android, NSUserDefaults with
  `synchronize()` on iOS, localStorage on the web), so a crash, a failure offline or one before signing in is sent later.
  It keeps the newest 50 and the same bug at most 3 times per launch.
- **Crash handlers** (`installCrashHandler`, installed by `initKoin`): Android's default uncaught exception handler
  (then the system's, which closes the app); Kotlin/Native's unhandled exception hook on iOS (crashes in Swift are not
  seen); the window's `error` and `unhandledrejection` events on the web (an uncaught coroutine exception only reaches
  the browser console there).
- **Sending.** `ErrorReportUploader`, run by `App` while the UI lives: with a session and something queued it waits 3 s
  and sends in batches of 20. Its own failures are never reported (it does not use `safeCall`); the reports stay queued for
  the next report, sign-in or launch. `report_client_errors` is in `CACHE_NEUTRAL_RPCS`: it invalidates nothing.
- **Objection.** Reports rest on legitimate interest, so anyone may object (GDPR art. 21) with the Profile switch
  "Send error reports" (`set_error_reports`, which also deletes what was stored; details in
  [profile](features/profile.md)). The choice lives in the database, so it holds on every device. Before each upload
  the uploader asks `error_reports_enabled`; if the person objected it drops the queue unsent and `ErrorReporter` queues
  nothing more in that run. The choice is not kept on the device: until that first answer a launch may queue reports,
  which never leave it. The database refuses their reports too. `set_error_reports` is an ordinary write: it
  invalidates the whole cache, which is fine for a switch flipped rarely.
- **Reading them.** In the dashboard's SQL editor: `select * from client_error_groups order by last_seen desc;` lists one
  row per bug; `select * from client_errors where fingerprint = '…' order by received_at desc;` shows its reports.

## Money and formatting

- `ui/format/MoneyFormat.kt`: `formatMoney(amountCents, currencyCode, languageTag)` gives `1.298,15 €` for `es`,
  `€1,298.15` otherwise; only the euro has a symbol, other currencies show their ISO code (`USD 1,298.15`).
- Money colours (`ui/theme/MoneyColors.kt`): `MoneyColors(inflow, outflow, neutral, negative)` provided by `SobreioTheme` through
  `LocalMoneyColors`, chosen by dark/light and the colour-blind preference (`moneyColors(dark, colorBlindSafe)`); `moneyColorFor(role,
  amount, colors, ink)` is the pure rule behind `ui/components/MoneyText` (Flow: positive inflow with "+", otherwise outflow;
  Transfer: neutral; Balance: ink, `negative` below zero; Plain: ink; `ink` overrides that colour, paper text on the dark hero card). The destructive red (`error`) never changes. The preference
  lives in `AppPreferencesStore` (`data/local`, `SettingsAppPreferencesStore`, per device); `App` observes it and the Profile screen
  has the "Accessibility" switch. Option lists (`EntityOption.balance`: `MoneyAmount`) show balances as `MoneyText`.

## Delete from another screen (movement detail)

A screen that is popped cannot show an Undo, and the hide-and-Undo of a movement lives in the list below it. So the movement detail does not delete: it
leaves the movement in `MovementDeleteHandoff` (`ui/movementdetail`, a Koin single holding one request) and closes. Every screen that can show a movement's
row calls `ClaimMovementDeletes { … }` in its Route: while it is resumed it takes the request (once, atomically) and runs its own delete
(`MovementsViewModel`, `AccountDetailViewModel`, `EnvelopeDetailViewModel`: hide through `PendingDeletions`, `UndoController.show(movementDeleteAction(...))`). A screen that is not on top, or not
shown in a two-pane window, claims it when it comes back, so the delete is never run twice nor lost.

## Look and feel

- Search and notices: every search box is a `SearchField` (compact pill, placeholder, clear X); a note about a consequence
  or state is an `InlineNotice` (flat tint, icon, tones Info / Warning / Suggestion, warning amber from
  `noticeWarningContainer` in `RoleColors.kt`); `FormNote` stays for one-line captions under a field.
- Visual style: flat, no shadows or tonal elevation (`surfaceTint` equals the paper colour, sheets and dialogs set
  elevation 0); one white/paper background everywhere and the brand black clearly present (`PrimaryButton`, avatars, the
  selected tab with an ink indicator); red (`error`) only for destructive actions (`DestructiveButton`, the Delete and
  Leave swipe action). No dividers and no settings-style rows with chevrons: separate with spacing (the one exception is the thin
  inset line inside an `ExpandableSurface` between its header and its body, and between the rows of a `CollapsibleListSection`). Corners come from
  `SobreioShapes` (`medium`, 10 dp, is the group avatar's radius at 40 dp) for buttons, snackbars, swipe actions and fields outside a section (inside a `FormSection` tiles and fields take its inner 4 dp).
  Forms: a `FormSection` is one segmented block (tiles 2 dp apart, outer corners `large` 14 dp, inner corners 4 dp through `LocalTileShape` / `tileShape()`, 24 dp between sections); text fields are filled soft fields in the tile grey with no outline (`softTextFieldColors()`).
  There is no FAB anywhere. Components: `PrimaryButton`, `SecondaryButton` (soft grey), `DestructiveButton` (all on
  `FlatButton`, with `isLoading`), `FlatBottomSheet`, `FlatSnackbarHost`, `UndoSnackbarHost`, `SwipeActionsRow`.
- Expand and collapse: one pattern, `ExpandableSurface` (`ui/components`, corners `large` 14 dp alone, the section's inner 4 dp inside a `FormSection`): header (label, preview, chevron) and body are
  the same grey surface, the body starts under a divider. `ExpandableFormTile`, `EntitySelect` (up to 8 options inline without search;
  more open an `EntityPickerSheet` with search, or stay inline with a search box when `insideSheet`), `TagPicker` (chosen tags as chips in the header, removable chips in the body) and
  `CollapsibleListSection` are built on it. The selected option is marked with a primary check and a medium-weight name, no grey row.
- Hero card (`ui/components/HeroCard.kt`, tokens in `ui/theme/HeroColors.kt`): the main figure of a tab (Group: free at the end of the period;
  Accounts: total in accounts; Envelopes: free to distribute, i.e. Unassigned; Movements: net of the period) lives in a `HeroCard`, never in a loose header. `HeroCard` is a fixed `HeroCardHeight` (124 dp: label with its context at the right, the figure and ONE footer line; no chart or rows inside, whatever explains the figure opens when the card is tapped; the four tabs share it; no border, ring or shadow) dark card with `SobreioShapes.large` that spreads its content top to bottom; `HeroLabel` is the
  card's text at 85 % alpha; `HeroFigure` draws the big figure through `MoneyText(Plain, ink = onHeroContainer)`, so it is ALWAYS
  white, and a negative one gets a "Below zero" chip (`showsBelowZeroChip`; light background, text in the LIGHT palette's negative
  colour so it contrasts); any other figure on the card is a `MoneyText` Plain with `ink = onHeroContainer`; the footer is one `HeroLabel` (bodySmall) line; `HeroLabel(alpha)` gives muted captions. Tokens: `MaterialTheme.colorScheme.heroContainer` / `onHeroContainer`, from `HeroColors` provided by `SobreioTheme`
  (`LocalHeroColors`, `heroColors(dark, colorBlindSafe)`): light `#0C0C0C` / paper; dark `#2D2D2A` / `#F4F4F4` (`primary` is near-white
  in dark mode, so it is not used); `negativeOnContainer` is the dark palette's negative for lines and text drawn on the card.
- Section titles (`ui/components/ListSectionTitle.kt`): ONE `SectionTitle` is shared by `ListSectionTitle` and `FormSection`: a 2 dp rule in `onBackground` (the hero card's black; white in dark) over the title in ink, 16 sp semibold, on tabs, details and zoomed pages. `LocalSectionRule` (false inside `FormScaffold` and `FlatBottomSheet`) turns the rule off there, where titles stay small and muted; a day of the Movements list is not a section (`ruled = false`). Tokens: `MaterialTheme.colorScheme.heroContainer` / `onHeroContainer`, from `HeroColors` provided by `SobreioTheme`
- Theme in `ui/theme` (one `LightPaper`/`DarkPaper` background for `background`, `surface` and the lower containers;
  `LightSoft`/`DarkSoft` for higher containers, chips and secondary buttons; `LightRed`/`DarkRed` for `error`; colours as
  in the prototype, no hardcoded colours in composables). Fonts: Lexend with `ss01`/`zero`, Inter with tabular figures; the typography is built in a
  composable because fonts are Compose resources).
- Appearance components (colour and icon are inline in the group form; accounts and envelopes will use them too): `ui/theme/EntityColor` is the fixed 18-colour palette (eight deep and eight medium hues plus Brown and Slate; any two at least 12 apart in CIEDE2000, light and dark, checked by `EntityColorTest`; `TagColor` is a 14-colour pastel palette with the same rule; the DB
  `color` column stores the light `#RRGGBB`, `fromHex` is case-insensitive, also reads `legacyHexes`, the colours of earlier palettes mapped to their nearest current one so stored rows need no data change, and is null for unknown; `dark` is a lighter
  variant; white content keeps at least 3:1 on both, checked by `EntityColorTest`); `ui/components/IconCatalog` holds the icon sections per `IconCategory` (Group 34, Account 32, Envelope 90, in sections such as Food, Home, Transport, Health and care, Family and pets, Shopping, Leisure, Finance, Work and education; a key may sit in several sections of different categories, and may move between sections of one category;
  keys are snake_case English, stored in the DB `icon` column, never rename them; `iconFor` is null for unknown keys).
  Components: `EntityAvatar` (`GroupAvatar` delegates to it), `ColorPicker`, `IconPicker` (used directly in the
  forms, no sheet) and `EntitySelect` (see the Rules of `AGENTS.md`; the holder is "Joint"/"Common" plus one option per member, hidden with a single member). Members come from `MemberRepository.getMembers` (`account_group_members`
  with `profiles!inner(display_name)`, current members only). Icon, section and colour names are string resources
  (`icon_<key>`, `icon_section_<id>`, `color_<key>`).
- The `ic_*` drawables in `composeResources/drawable` are icons prepared for the coming screens.
- Recomposition: `shared/compose-stability.conf` tells the Compose compiler that `kotlinx.datetime` types, `kotlin.time.Instant`
  and the read-only collections are stable, so the domain models and every `UiState` are stable and a row whose data did not
  change skips recomposing after a reload (with strong skipping alone it only skips when it is the very same instance).
  `./gradlew :shared:compileAndroidMain -Psobreio.composeReports=true` writes the reports to `shared/build/compose_compiler/`:
  no class of `domain.model` or `ui` should be unstable. Lazy lists with several kinds of rows give each `item` /
  `items` a `contentType` (title, day header, row), so a scrolled-out row is reused only for a row of its kind.
- Startup: the Android app ships a baseline profile (`app/src/release/generated/baselineProfiles/`, `androidx.profileinstaller`
  installs it), generated by the `:baselineprofile` module (a `com.android.test` module with Macrobenchmark and UiAutomator:
  `BaselineProfileGenerator` launches, signs in with the demo account if needed, opens «Casa grande» and tours the four tabs;
  `StartupBenchmark` measures a cold start without and with the profile). `ReportDrawnWhen` (`ui/components/ReportDrawn.kt`,
  `Activity.reportFullyDrawn` on Android, nothing elsewhere) marks the end of a launch: the Group tab with its figures, the
  list of groups or sign-in. How to regenerate and measure: README, "Perfil de arranque".

## Charts

- Charts (`ui/components/charts`, Canvas only, no library): `BalanceLineChart(past, projection, todayX, texts: LineChartTexts,
  contentDescription)` (2 dp ink line, 10 % area, dashed lighter projection, today hairline, end dot with ring, crosshair
  and tooltip on touch or drag; the selection clears on a press outside the chart or when the page scrolls) and `GroupedColumnChart(series: List<ColumnSeries>, groups: List<ColumnGroup>, formatY,
  formatValue, contentDescription)` (columns up to 24 dp, 4 dp rounded free end, 2 dp gap, legend above, tooltip per group).
  Shared: `ChartTooltip`, `ChartLegend`, `chartTouch`, and the pure maths in `ChartMath.kt` (`niceTicks`, `compactAmount`,
  `LinearScale`, `nearestIndex`, `evenPositions`, `slotAt`), unit tested. Series colours are the money colours (`LocalMoneyColors`): In = `inflow`, Out =
  `outflow` (ink); the balance line uses `primary` and the part of the line and its area below zero is drawn in
  `negative` (clipped at the zero line). Gridlines are `outlineVariant`; axis text is muted, never in the series colour.
- Chart zoom (plan phase 5.1, `ui/components/charts/ChartZoom.kt`): `App` installs `ChartZoomHost` once around the navigation
  (a `SharedTransitionLayout` and one full-screen page drawn above everything). A chart card is wrapped in
  `ZoomableChart(key)`; `rememberChartZoom(key, title) { content }` returns the function that opens the page; the card and the
  page share their bounds (`sharedElementWithCallerManagedVisibility`, 350 ms), so the card grows into the page and shrinks back
  on the X, system back or the gesture (`NavigationBackHandler` while open). Section charts open from `ChartZoomButton` (an
  "Enlarge chart" icon in `FormSection(action = …)`): account balance (range chips, chart at `ZoomedChartHeight` 360 dp and every
  point), account and Group in/out and the envelope chart (each period's figures in a `ChartTable`). The hero cards of Group and Accounts and the Movements totals card no longer
  zoom: they open the routes `GroupProjection`, `AccountsTotal` and `MovementsReport` ("Adaptive layout"), which show a `DayLineChart` (a `BalanceLineChart` with axes and crosshair) and
  every day's figure. `ChartTable` only shows the rows the chart draws; nothing is computed. `BalanceLineChart` and
  `GroupedColumnChart` take `height` (defaults `BalanceChartHeight` 220 dp and `FlowsChartHeight` 200 dp).
- Chart horizons (D-59, `domain/model/ChartWindow.kt`): a balance chart starts at `history_start` (the first movement) when
  that is later than its `PastRange` (1, 3, 6 or 12 months back), so a new group sees no months of zeros; a projection runs
  to the end of the last of its `AheadRange` periods (3, 6 or 12 counting the current one, default 3) read from
  `period_calendar`, never only to the end of the period, so it never shrinks to a dot on the last day. `chartWindow` turns
  those answers into `ChartWindow(from, until, periodStarts)`; `BalanceLineChart`, `DayLineChart` and `FreeProjectionChart`
  draw a dotted line at each `periodStarts`. The zoomed pages hold `ChartRangeChips` (Back and Ahead rows); the small chart
  follows the range chosen there. Without the calendar the reads fall back to the database's default (end of the period).

## Help texts

- Help texts (plan phase 5.4): every icon-only button shows its accessible name on long press (`LabelTooltip`; `BackButton`,
  `MenuButton`, `AddIconButton`, the header gear, search and close, steppers, clear date, password eye and the zoom's X were
  wrapped). `ui/components/InfoButton.kt`: `InfoButton(title, paragraphs)` is a 16 dp ⓘ (32 dp target) that opens a
  `FlatBottomSheet` with string-resource paragraphs; `HeroLabelWithInfo` puts one after a hero label in the card's colours, and
  `StatCard(info = …)` after its title. Used for really free today, free to distribute, total in accounts,
  an envelope's "This period" and "Really free" (`info_*` strings).
- Help link (D-60): the app holds no website address. `AppLinksRepository.getFaq()` reads the `app_links` row `faq`
  (`url_es`, `url_en`; `SupabaseAppLinksRepository`, cached by `CachedAppLinksRepository`; it is a table read, so it needs no
  `READ_ONLY_RPCS` entry) and `HelpLinksProvider` (installed in `NavigationWrapper` around `AppNavigation`, so only with a session;
  `HelpLinksViewModel`, keyed by user) offers it through `LocalHelpLinks`. `HelpLinks.faqUrl(languageTag, anchor)` picks the
  language (Spanish for any Spanish locale) and appends `#anchor`; a failed read or a database without the table leaves it
  null and every help entry hides. `InfoButton(helpAnchor = …)`, `HeroLabelWithInfo(helpAnchor = …)` and
  `StatCard(infoHelpAnchor = …)` add a "More in the help" button to the sheet when the link is known. The anchors are the
  slugs of the questions in `Sobre-IO-WEB` (`src/content/faq/`, the same in both languages, never renamed) and are wired only
  where the question is about that figure: really free today `libre-de-verdad`, free to distribute `sin-asignar`, total in accounts
  `cuentas-y-sobres`, envelope period `periodos`; the envelope's "Really free" has no
  matching question and no link. Profile has the "Frequently asked questions" tile ([profile](features/profile.md)).

## Continuous integration

- CI builds Android and compiles the web target (`:app:assembleDebug :shared:testAndroidHostTest :app:lintDebug
  :shared:compileKotlinWasmJs`, job `build`); the `ios` job, on a macOS runner, compiles the shared code for both iOS
  targets (`:shared:compileKotlinIosSimulatorArm64 :shared:compileKotlinIosArm64`, Kotlin/Native toolchain cached in
  `~/.konan`). The Xcode app itself is not built in CI: it needs signing.
- `web-release.yml`: when a GitHub Release is published, builds the web app against the hosted Supabase (repository
  variables `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`, optional `GOOGLE_WEB_CLIENT_ID`: public values, not secrets) and
  attaches `sobre-io-web-X.Y.Z.zip` to the Release. `Sobre-IO-WEB` puts it in `/app/` on its next deploy.
- The database has its own CI in `Sobre-IO-DB` (`ci.yml`, job `database`) and a nightly encrypted backup (`backup.yml`).
  A change that needs a migration merges there first; the app copes with a database that does not have it yet.

## Web

- The `wasmJs` target of `:shared` is the web app: the same `App()` in a `ComposeViewport` over the page body
  (`wasmJsMain/kotlin/.../Main.kt`), served by `Sobre-IO-WEB` at the single URL `/app/` (no browser history routes in
  1.1: back is the app's own button). `index.html` loads `sobreio.js` as an ES module only when the browser has WasmGC;
  otherwise it explains which browsers work and links the APK.
- Platform pieces (`wasmJsMain`): the Supabase URL is the connection's `urlIos`, as on iOS: `DEV_SUPABASE_URL_IOS` in a
  development run (a browser on the Mac reaches the local stack at 127.0.0.1, like the simulator), `PROD_SUPABASE_URL`
  (or `PROD_SUPABASE_URL_IOS`) in the production bundle; session and preferences in `localStorage` (supabase-kt and multiplatform-settings do it);
  the bank CSV through a hidden `<input type="file">` read as base64; exports and "Download my data" as a download link (no
  dialog: `Saved` at once); `deviceTimeZoneId()` from `Intl`, because `TimeZone.currentSystemDefault().id` is "SYSTEM" in
  the browser; every IANA zone from `@js-joda/timezone`, loaded in `Main.kt`. Google sign-in returns null until the OAuth
  redirect flow (plan 1.1, phase 6), so the button is hidden.
- Safari 27.2 (macOS and iOS) painted the web app white: WebKit bug 329421 (Compose CMP-10986), Skia's JS wrappers
  tail-call into its wasm and the JIT hands them NaN floats. `shared/webpack.config.d/skiko-no-tail-call.js` rewrites
  each wrapper of `skiko.mjs` so the call sits in a `try` (not a tail call) and fails the build when no wrapper is found
  or one survives minification. Remove it once Safari ships the WebKit fix (Safari Technology Preview 255 has it).
- Installable (PWA): `index.html` links `manifest.webmanifest` (scope and `start_url` `/app/`, `standalone`, paper `#ffffff`),
  the PNG icons in `icons/` (192 and 512, maskable variants with the icon at 80%, `apple-touch-icon` 180; regenerated from the
  brand SVG by `tools/web-icons.sh`) and the iOS meta tags. `pwa.js` (a same-origin file: the CSP of `/app/` allows only the
  hash of the WasmGC check inline) registers `sw.js` and keeps the `beforeinstallprompt` event in `window.sobreioPwa`.
  `sw.js` never touches other origins (Supabase) or non-GET requests; the shell is network first (a release shows up at
  once, the cache only answers offline) and `.wasm` files, named by content, are cache first. Its cache is named
  `sobreio-<sobreio.version>` (the token is replaced in `wasmJsProcessResources`), so a release deletes the old cache.
  `InstallAppNotice` (`ui/install`, shown under the Groups header) is the in-app offer: `expect fun rememberInstallApp()`
  is null on Android and iOS; in the browser it is `Native` (Chrome and Edge, calls the kept prompt) or `IosInstructions`
  (Share, Add to Home Screen, since Safari has no API), never when running `standalone` and not after the user dismissed it
  (`localStorage` key `sobreio.install.dismissed`).
- The bundle is two `.wasm` files (Skia and the app, about 19 MB, 6 MB compressed) and about 1.3 MB of JS.
  `pwa.js` preloads both (`<link rel="preload" as="fetch" crossorigin>`, only with WasmGC), so they download in parallel
  with `sobreio.js` instead of after it has loaded and run: the distribution task writes their content-hashed names in
  place of `__WASM_FILES__` (`shared/build.gradle.kts`); a development run keeps the placeholder and preloads nothing.
  On a first visit over a 20 Mbit/s, 150 ms link the wasm arrives 0.3–0.7 s earlier; later visits take it from the
  HTTP cache (`immutable`) or the service worker.
