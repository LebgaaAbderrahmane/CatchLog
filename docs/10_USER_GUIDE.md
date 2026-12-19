# CatchLog User Guide

> This guide describes the planned MVP workflow. Until an issue is implemented, the corresponding screen is a specification, not a claim about the current placeholder application.

## 1. Owner workflow

### Create a business account

1. Open CatchLog and choose **Create account**.
2. Select **Owner**.
3. Enter your name, email, password, business name, and business currency.
4. Submit the form and resolve any validation/authentication message.
5. After registration, open **Profile** to confirm the business and role.

CatchLog supports one business per Owner and one currency per business in the MVP.

### Register a vessel

1. Open **Vessels** and select **Add vessel**.
2. Enter a vessel name; registration number and notes are optional.
3. Save. The vessel is available for assigned Captains after synchronization.

Owners can edit or delete vessels. A deleted vessel cannot be used for a new trip, and existing history remains readable.

### Invite a Captain

1. Open **Profile → Captain invitations**.
2. Generate an invitation and share its code through a channel you trust.
3. The Captain uses the code during registration.

An invitation expires and can be used only once. Do not post it publicly or include it in project screenshots.

### Review trips and export

1. Open **Trips** to review trips belonging to your business.
2. Search by trip reference, area, notes, or vessel; filter by status/date; select newest/oldest departure or recently updated sorting.
3. Open a trip to see catches, expenses, sales, and the financial summary.
4. Select **Export CSV**, choose a document name/location in Android's document picker, and confirm the save.

Owners cannot edit Captain operational records in the MVP.

## 2. Captain workflow

### Join a business

1. Choose **Create account → Captain**.
2. Enter your name, email, password, and the Owner's invitation code.
3. Submit. An invalid, expired, or used invitation must be resolved with the Owner.
4. Confirm that the correct business appears in Profile.

### Create and start a trip

1. Open **Trips → New trip**.
2. Select an active vessel and departure time.
3. Optionally enter a general-area description and notes. Precise GPS is not collected.
4. Save the Draft, then select **Start trip** when work begins.

### Work offline

After a successful earlier login:

- Add catch entries with species, weight, and optional quality/notes.
- Add fuel, bait, ice, or other expenses.
- Leave and reopen the app; saved entries remain available.
- Watch the pending-sync indicator rather than assuming local data has reached the server.

First-time login/registration and password changes require connectivity.

### Record sales and submit

1. Add each sale with species, weight, total amount, and optional buyer.
2. Review the estimated revenue, operating cost, and result.
3. Select **Submit trip**.
4. Resolve missing catch/sale or other validation messages.

Submitted trips become read-only. The MVP does not provide post-submission corrections.

### Synchronize

1. Connect to the internet.
2. Open Home or Trips and select **Sync now**.
3. Wait for the result. If sync fails, saved local records remain pending.
4. Resolve authentication/membership errors before retrying permanent failures.

Background synchronization may also run when Android permits it; manual status is the reliable demonstration evidence.

## 3. Profile and account actions

All users can:

- View and edit permitted personal fields.
- Change their password with valid authentication/reauthentication.
- Log out, including while offline.
- Request account deletion.

Account deletion is destructive and requires confirmation. For Captains, authorized business trip history follows the documented retention/anonymization policy. For Owners, business operational data is deleted and other Captains become unassigned; their separate accounts are not deleted. Local data is handled according to the same policy.

## 4. Understanding trip results

```text
Estimated result = recorded sale totals − recorded operating expenses
```

The result is only as complete as the entries. It is not net accounting profit and does not automatically include salaries, taxes, debt, depreciation, or unpaid balances. CatchLog uses the business currency and kilograms, without currency conversion.

## 5. Common states and troubleshooting

| State/message | What to do |
|---|---|
| Offline / pending | Continue local work; sync after reconnecting. |
| Invalid credentials | Check email/password; avoid repeated rapid attempts. |
| Invalid or expired invite | Ask the Owner for a new invitation. |
| Session expired | Sign in online again; pending local records remain tied to the original account. |
| Sync conflict | Review the whole-trip choice carefully. **Keep local** retries your local trip version; **Use server** discards local changes for that trip after confirmation. No field-level merge is available. |
| Document picker cancelled or save failed | No successful export is claimed. Choose **Export CSV** again and select a writable location. |
| Submitted is read-only | Review only; post-submission correction is not in this MVP. |

Support messages should include synthetic record IDs where possible, never passwords, tokens, or invitation codes.
