# Profile and account deletion

<!-- Behaviour of the code as it is: keep it true. Change it in the same commit as the code it describes. -->

The user's name, the accessibility switch, the terms and privacy, "Send error reports" and "Download my data", deleting the account and the app version.

- Profile: the name is a field with a Save button (not blank, at most 100); `AuthRepository.updateDisplayName` updates
  `profiles.display_name` (what other members see) and the session's `name` metadata (what the app shows), and the
  screen shows the saved name at once. The email is read-only. After the accessibility section, "Help" (only when the help address is known): one tile, "Frequently asked questions", that
  opens the FAQ page of the website in the language of the configuration (`ProfileEvent.OpenDocument`, the Route opens it).
  The address is not in the screen's state: `ProfileRoute` reads it from `LocalHelpLinks` (see "Help texts" in
  [architecture](../architecture.md)) and passes `faqUrl` to the screen, so without a published link the section is absent.
  Then "Privacy and your data": the two legal documents, the "Send error reports" switch and
  "Download my data" (see [legal](legal.md)). The switch is the objection to error reports (GDPR art. 21, D-62): it reads
  `error_reports_enabled` (cached as catalog, `errorReports.enabled`, together with the legal status in one `revalidate`)
  and stays disabled until the database answers, so it never shows a choice the database did not give. Turning it off
  calls `set_error_reports(false)`, which deletes the reports already stored; the switch moves at once and goes back with
  the error under the section if the call fails. `ErrorReportsRepository` tells `ErrorReporter` every answer, so the
  device queue is dropped as soon as the person objects. At the very bottom a `DestructiveButton` "Delete account"
  pushes `DeleteAccount` (the column scrolls), and under it, centred and muted, "Version X.Y.Z": `ProfileRoute` passes
  `AppConfig.APP_VERSION` (generated from `sobreio.version` in `gradle.properties`, the same value as the Android
  `versionName` and the iOS `CFBundleShortVersionString`) as the screen's `appVersion`, so a reported problem can be tied
  to a release.
- Delete account (decision D-51; `ui/deleteaccount`, route `DeleteAccount`, level 2 of Groups above Profile,
  `DeleteAccountViewModel` with `AccountDeletionRepository`): `ScreenHeader` with back and title, an intro line and, from
  `account_deletion_preview()` (`DeletionPreviewItem`, `DeletionOutcome` Blocked / Delete / Leave, DTO `DeletionPreviewDto`),
  sections hidden when empty, each row an `EntityAvatar` (group colour and icon) and the name: first "First name another owner"
  (blocked: the only owner of a group with other members; a row opens that group's `GroupSettings(groupId)`, where roles change,
  and the preview reloads when the screen is shown again), then "Deleted for good" (the only member) and "You will leave" (with the
  note that their movements stay, signed as "Deleted user"). Then a muted line (email and sign-in removed, cannot be undone), a
  `Switch` tile "I understand this cannot be undone" and a `DestructiveButton` with `isLoading`, enabled only with the switch on,
  the preview loaded and nothing blocked. The switch is the confirmation: no dialog. A load failure shows a retry; a delete failure
  shows under the switch and reads the preview again. `SupabaseAccountDeletionRepository.deleteAccount` calls the Edge Function
  `delete-account` (`supabase-kt` `functions-kt`, installed in `buildSupabaseClient`, POST with the user's JWT, no body) and, on
  success, clears the user's `LastGroupStore` and `LastAccountStore.clear(userId)` entries and closes the session locally
  (`signOut(SignOutScope.LOCAL)`: the user no longer exists, so the server cannot revoke it); the session-driven root then shows the
  sign-in screens. Function errors: the function answers `{"code","message"}`; a `RestException` is mapped by
  `ErrorMapper.fromFunctionBody` (reads `code` from `RestException.description`, else from the response body) with the same rules as
  RPC codes (`auth_delete_failed` and unreadable bodies are `Unknown`, retry is safe); `FZ023` ("a group blocks it") has its own message.
