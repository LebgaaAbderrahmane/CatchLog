# CL-030 — Validated XML Forms, Accessibility, and UI State Polish

| Item | Value |
|---|---|
| Issue | `CL-030` (`#24`) — form, accessibility, and state-handling polish |
| Accountable owner | Role B — Moumennjr; implemented in this batch by Role A at the user's request on top of Role B's feature screens |
| Status | Targeted polish implemented and verified; ready for Role B review/co-sign |
| Date | 2026-12-20 |
| Branch | `feature/CL-030-ui-polish-accessibility` on top of PR #60 (`b1e1c81`) |
| Device/API | Headless `Pixel_6_Pro` AVD, API 37; animations disabled |
| Hosted/device boundary | No backend/RLS/schema changes in this issue; all repository/error contracts unchanged |

## 1. Audit summary by workflow

| Area | Existing behavior verified | Targeted changes |
|---|---|---|
| Login | Inline required/format errors, server error live region, disabled/progress on submit, duplicate-submit guard, input retained after recoverable error, rotation preserves form through ViewModel | `SavedStateHandle` restores email only; password never saved in SavedState and `android:saveEnabled="false"`; first invalid field receives focus/scroll; email Next moves to password; password/Done submits |
| Signup Owner/Captain | Specific validation per role and invite code, password mismatch/invalid invite messages, one-time confirmation screen, duplicate-submit guard, rotation restore | `SavedStateHandle` restores full name, email, business name, currency, invite code (never password); password field excluded from view SavedState; first invalid field focus; Next/Done keyboard flow |
| Profile edit | Required/format/too-long errors, save success/error live region, disabled fields while saving, one-time result message | Unsaved full name/phone draft restored through `SavedStateHandle` without server data overwriting it; first invalid field focus; Next/Done keyboard flow |
| Change password | Current/new/confirm validation including mismatch, recoverable error retains text, success clears passwords, updating guard | Password fields excluded from view SavedState (`saveEnabled=false`); no password keys in `SavedStateHandle`; mismatch/required first-error focus; Next/Done submits; success message remains one-time |
| Delete account | Role/impact warnings, pending/offline notices, typed-email required/mismatch, online-only destructive button, duplicate-submit guard, safe error codes, back stack cleared on success | Confirmation email error focuses/scrolls to the field; destructive action intentionally does **not** trigger from IME Done (explicit tap/confirmation remains required) |
| Vessels | Owner CRUD, validation, delete confirmation, loading/error/content states, 48dp controls, rotation restore | Editor draft restored via `SavedStateHandle`; first invalid field focus; Next keyboard movement; distinct empty state (`No vessels yet` explanation); single merged TalkBack item label including registration |
| Trips | Lifecycle/immutability UI, validation, draft delete confirmation, distinct no-trips/no-results, sync/conflict/read-only notices, CSV export states | Editor draft fields + vessel selection restored via `SavedStateHandle`; first invalid field focus; Next keyboard movement; trip list filters/search/sort/vessel restored via `SavedStateHandle`; search IME action dismisses keyboard; single merged TalkBack item label including reference/status/meta |
| Catch / Expense / Sale entries | Type-specific validation and error clearing, read-only Owner/Submitted notice, delete confirmation, rotation restore, progress/error states | Type-specific draft fields and expense category restored via `SavedStateHandle`; first invalid field focus ordered per active type; Next keyboard flow; sale buyer Done saves; distinct empty titles/messages for each entry type; entry TalkBack label includes details |
| Search/filter/sort | Invalid date-format/range messages, clear filters, result counts, no-results vs empty distinction | Filter state survives process recreation through `SavedStateHandle`; IME Search clears focus and hides keyboard |
| Sync/conflict | Distinct offline, pending, syncing, retryable/fatal error, conflict, and resolved messages; Keep local/Use server confirmation; no auth failures hidden as offline | Audited existing implementation; no behavioral change required. Covered by existing sync/conflict tests |
| CSV export | Document picker cancellation, progress, success/failure messages, duplicate-export guard, rotation-safe pending export holder | Audited; no change required. Existing export tests remain green |

## 2. Reusable corrections

- `FormStateRestorationTest` (JVM, `app/src/test/.../ui/common/`) verifies SavedStateHandle patterns for all production form ViewModels and list filters; only ordinary input keys are persisted.
- `TextInputEditText` password fields use `android:saveEnabled="false"` in login, signup, and change-password XML layouts. Passwords still survive rotation through the ViewModel; process recreation intentionally drops them.
- `ui/common/FormErrorFocus.kt` focuses and scrolls to the first newly invalid field once per validation-error episode, without stealing focus from subsequent edits.
- `ui/common/FormKeyboard.kt` standardizes `Next` (focus + scroll), `Done` (form-specific submit/save), and `Search` (apply live + dismiss keyboard).
- `ValidationMessages` helpers and `TextInputLayout` error/live-region patterns continue to provide specific string-resource messages; no raw exception text or field errors from backend contracts are shown.
- All `MaterialToolbar` layouts with a navigation icon now set `app:navigationContentDescription="@string/navigate_up"`.
- List item layouts (`item_trip`, `item_vessel`, `item_entry`) suppress duplicate child announcements (`importantForAccessibility="no"`) and expose one merged content description with the useful context.

## 3. Verification evidence

### Automated suites

| Suite | Result |
|---|---|
| JVM `:app:testDebugUnitTest` | **123 tests, 0 failures** (8 new `FormStateRestorationTest` tests: login/signup non-secret draft + no password persistence, profile edit, vessel editor, trip editor + edit mode, catch/expense entry editor, trip list filters) |
| Instrumented `:app:connectedDebugAndroidTest` (API 37 AVD) | **94 tests, 0 failures, 0 skipped** (6 new `FormPolishAccessibilityTest`: login/signup first-error focus, password SavedState exclusion, IME Next/Done login, rotation password via ViewModel, list accessibility descriptions, vessel distinct empty state; existing form/list/rotation/conflict/export tests updated for distinct empty strings) |
| Lint / APK builds | `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest` passed |

### Manual/emulator spot checks (API 37 headless, synthetic data only)

- **TalkBack:** enabled `com.google.android.marvin.talkback/.TalkBackService` on the emulator and inspected the login screen accessibility tree: logo description, Email/Password fields with labels, Show password toggle, Sign in/Create Owner/Join as Captain controls all present with meaningful names. List items expose one merged description (verified in Espresso with `withContentDescription` for trip/vessel items and by adapter implementation for entry items); toolbars expose “Navigate up.”
- **Keyboard:** Espresso `pressImeActionButton` verified email Next moves focus to password and password Done submits login. Form-specific Next/Done listeners are wired across login/signup/profile/password/vessel/trip/entry forms; multiline notes remain multiline without accidental Done submissions.
- **Font scale:** set `font_scale=1.3` on the baseline 1440×3120 AVD; login fields, buttons, and notices remained visible and reachable.
- **Small screen spot check:** temporarily set 1080×1920 with `font_scale=1.3`; login stays usable with scrolling (`Join as Captain` required a scroll and became fully visible after scrolling). No horizontal clipping/crash observed.
- **Contrast (WCAG ratios computed from `colors.xml`):**

| Pair | Ratio | Result |
|---|---:|---|
| Primary text `#102A3A` on background `#F7FAFC` | 14.17:1 | AA pass |
| Primary text on surface `#EAF5F6` | 13.36:1 | AA pass |
| Secondary text `#526075` on background | 6.09:1 | AA pass |
| Secondary text on surface | 5.74:1 | AA pass |
| Primary `#10324A` on background/white | 12.70:1 / 13.32:1 | AA pass |
| Error `#B3261E` on background/surface | 6.24:1 / 5.88:1 | AA pass |
| White on error/primary | 6.54:1 / 13.32:1 | AA pass |
| Outline `#6B7A8C` on background (non-text outline) | 4.18:1 | Passes 3:1 UI-component threshold |

## 4. Checklist

- [x] Required forms reject invalid input with specific messages and retain unrelated valid input.
- [x] Critical forms support keyboard Next/Done and visible focus movement; first invalid field receives focus.
- [x] Touch targets remain at least `48dp` through existing dimens/button minimums; toolbar and list labels are meaningful.
- [x] Ordinary form input and trip filters restore across process recreation via `SavedStateHandle`; passwords are excluded from SavedState and view restore.
- [x] Empty states are distinct per list (trips, no-results, vessels, catches, expenses, sales); offline/pending/syncing/failure/conflict/read-only explanations remain distinct.
- [x] Destructive actions retain explicit confirmation; duplicate-submit/export guards and one-time messages remain in place.
- [x] No repository, RLS, or backend contract changes; authorization errors are not hidden as offline errors.
- [x] No new high-severity accessibility/navigation/validation regression in automated suites.

## 5. Residual limitations

- Full spoken TalkBack traversal of every screen was not recorded; accessibility tree/labels and critical flow semantics were verified, and Role B should perform a final spoken walkthrough during presentation rehearsal.
- The small-screen result above is a spot check at the agreed baseline density/font policy; tablet/large-screen redesign remains out of scope.
- The `SampleForm` pattern retains its rotation/ViewModel behavior; production form families use SavedStateHandle restoration as listed above.
