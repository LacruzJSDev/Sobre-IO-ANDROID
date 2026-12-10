# Movement detail

<!-- Behaviour of the code as it is: keep it true. Change it in the same commit as the code it describes. -->

One movement: what it is, what goes with it and what happened to it. It shows and never manages.

- Movement detail (`ui/movementdetail`, routes `MovementDetail(groupId, movementId, source)` and `MovementDetailOver(...)`, same screen, `MovementDetailViewModel`,
  `MovementDetailRoute`): opened by tapping a movement row, wherever movements are listed. Swiping a row stays as it was. Beside the Movements tab's
  list it is the detail pane (`MovementDetail`, `detailPane`: it replaces the report on a tablet or in landscape; a plain push on a phone). Over a list that is
  already an extra pane (the movements of an account, an envelope or a tag) and over an account's or an envelope's detail (their «Últimos movimientos» rows are tappable)
  it is `MovementDetailOver` (`extraPane`, like `CommitmentDetail`), so what it came from stays under it and back returns there.
- Reads: `MovementDetailRepository.getDetail(id, source)` (`data/repository/SupabaseMovementDetailRepository`): the row of `transactions` or `account_transfers`
  (every kind, with `created_by`), its `transaction_tags`, and the origin: the `commitment_occurrences` row that points at it (its commitment's name) or the
  `bank_import_rows` row (its `bank_imports` file and tag). Plain table reads, no RPC (`READ_ONLY_RPCS` unchanged); `CachedMovementDetailRepository` caches them in the money scope,
  which every write to those tables drops. Names of the account, the envelope, the tags and who entered it come from the cached Account, Envelope, Tag and Member repositories, all
  started at once through `revalidate`. A voided or unknown row is `NotFound` (the screen's error with Retry); a refresh that fails keeps what is on screen.
- Top: the amount (`MoneyText`, role Flow with its sign; an account transfer is one unsigned Transfer figure), then "<type> · <date>". Section «Datos» / "Details" (one `FormSection` of tiles):
  account › (a transfer: From › and To ›), envelope › (not for transfers; "Unassigned" by its translated name), tags (or "No tags"), note, registered by, and the commitment ›
  or the bank import it came from, when there is one. The › rows open that account or envelope (`AccountDetail` / `EnvelopeDetail`, replacing the detail on a tablet, pushed on a phone),
  the commitment (`CommitmentDetail` of the movement's account) or, for an import, the account's movements filtered by the import's tag (`AccountMovements(tagId)`). Section «Historial» / "History":
  `MovementHistorySection` with `MovementHistoryViewModel` (`audit_log`, D-41), read again each time the screen is shown; it lives only here, no longer at the end of the edit form.
- Top bar: ✎ opens `MovementForm` to edit (expenses, incomes and account transfers: `Movement.canEdit`), and ⋯ has Duplicate and Delete. Duplicate opens the new-movement form
  prefilled from this one (kind, account or accounts, amount, and for an expense or income its envelope, notes and tags; the date is the group's today): the list offers no duplicate, so
  `MovementPrefill` grew `envelopeId`, `notes` and `tagIds` and the `MovementForm` route the matching `prefill*` fields; an envelope or tag that is no longer live is dropped. Not offered for adjustments, contribution
  legs or the receiving side of a transfer. An archived group or one pending deletion shows neither. Like the lists' swipes, any member may; the database decides.
- Delete (no dialog): the ViewModel leaves the movement in `MovementDeleteHandoff` (a Koin single holding one request) and the Route closes the detail. The first screen that is on top and resumed takes it
  exactly once (`ClaimMovementDeletes(refresh) { … }`, in the same effect as the screen's first Refresh and right after it, so that Refresh's `commit()` of an older delete can never make this one final; it keeps listening while resumed): `MovementsViewModel` (tab, account, envelope and tag lists), `AccountDetailViewModel` or `EnvelopeDetailViewModel`. It hides the row at once through its own
  `PendingDeletions` and shows the Undo snackbar (`movementDeleteAction`, shared with the list's swipe: the void is written when the snackbar ends, `void_group_transfer` for a contribution leg).
  The two details gained an `UndoController` and a snackbar host for it (the envelope detail had none).
- Not here: filters, search, creating. Changing something is the form's job.
