# Browser acceptance cases
Run these on disposable demo data and record actual outcomes.

A. Sign in as owner and create an employee. Sign in as that employee in a second browser. Search "hamida", check prices and stock, then request /owner. Expect access denied. Delete the employee in the owner browser. The next employee catalogue request should redirect to login. Creating another employee with the old username should not restore the old session.

B. Add two editions of the same title with different edition labels, prices and opening quantities. Search by title and verify both. Edit one price and verify the other edition is unaffected.

C. With 20 copies of an edition, sell three, return one on an eligible sale, place an order for ten and receive six. Expect stock of 17, 18, 18 and 24, with four still pending. Attempt to receive five more and confirm stock stays at 24.

D. Stop and restart the application in the same working directory. Confirm that the catalogue, original sale and supplier receipts survive. Restore a stopped-store backup into a fresh directory and check the same records.

E. Create a supplier, link an edition before ordering, and confirm there is no stock change. Order 400, receive 300 and verify 100 remain pending. Capture the employee catalogue, a counter transaction and the partial order after a successful Spring launch. Record actual outcomes against this release.

## Case A evidence · Employee access and account removal

**Passed on 6 December 2026.** Separate Chromium sessions used a disposable Bookstore 0.2.0 instance backed by `jdbc:h2:mem:bookstorecasea`.

| Check | Observed result |
| --- | --- |
| Owner creates an employee, who signs in and searches for `hamida` | The employee catalogue showed the Khyber Pakhtunkhwa edition at PKR 840.00 with 12 available and the Punjab edition at PKR 820.00 with 6 available. [Employee catalogue](evidence/case-a-employee-catalogue.png) |
| Employee directly requests `/owner` | The request returned HTTP 403. [Access denied](evidence/case-a-owner-access-denied.png) |
| Owner deletes the account | The employee's next catalogue request redirected to sign-in. [Sign-in after deletion](evidence/case-a-deleted-session-login.png) |
| Owner creates a replacement with the same username | A second original session, kept signed in until after recreation, was also redirected to sign-in. The replacement could sign in with a fresh session. |

## Case B evidence · Edition-specific prices

**Passed on 6 December 2026** on a disposable file-backed H2 instance. Two editions of the same demonstration title appeared in one search. Changing the Paperback price from PKR 350.00 to PKR 375.00 preserved its stock of 11 and the Hardcover price of PKR 650.00 and stock of 4. [Edition search](evidence/case-b-edition-prices.png)

## Case C evidence · Paramount sale and return

Observed on 6 December 2026 in the Ubuntu browser as owner. Sale #1 shows three copies of *Paramount Computer My Companion Book-1 (Affiliated)*, 1st edition, sold on 5 December 2026. Its returned count is one, and the returns history records one copy against sale #1 on 6 December 2026. The catalogue shows 18 available. The owner reported 17 available before the return.

- [Sale and linked return](evidence/case-c-sale-1-return.png)
- [Catalogue showing 18 available](evidence/case-c-paramount-stock-18.png)

The return and resulting stock check passed on the owner's running app.

## Case C evidence · Supplier order and partial receipt

**Passed on 6 December 2026.** Chromium ran against a separate Bookstore 0.2.0 instance using `jdbc:h2:mem:bookstorecasec`. The seeded Paramount 1st edition started at 20 available. An in-store sale of three took it to 17, and a linked return of one restored it to 18.

| Action on demo order #1 | Received | Pending | Available | Evidence |
| --- | ---: | ---: | ---: | --- |
| Order 10 copies | 0 | 10 | 18 | [Purchase order](evidence/case-c-order-10.png) |
| Receive 6 copies | 6 | 4 | 24 | [Order and linked receipt](evidence/case-c-partial-receipt-6.png) |
| Attempt to receive 5 more | 6 | 4 | 24 | [Rejection and receipt history](evidence/case-c-excess-receipt-rejected.png), [final catalogue stock](evidence/case-c-paramount-stock-24.png) |

The excess receipt was rejected because only four copies remained pending. The order still had exactly one receipt.

## Case D evidence · H2 restart and recovery

**Passed on 6 December 2026** with a disposable file-backed H2 store. A normal restart preserved 317 Paramount copies, a sale of three at PKR 225.00 each, and an order for 400 with one receipt for 300 and 100 still open. With the app stopped, the backup and restore scripts recreated the database file byte-for-byte in a fresh directory. A separate application launch against the restored file reproduced all four records and balances. [Restarted store](evidence/case-d-restart.png) · [Restored store](evidence/case-d-restore.png)

## Case E evidence · Supplier listing and bulk order

**Passed on 6 December 2026** in the same disposable store prepared for Case D. Linking the supplier to the edition before its first order left stock at 17. Placing an order for 400 also left stock at 17. The linked receipt for 300 raised stock to 317 and left 100 pending. [Supplier link](evidence/case-e-supplier-link.png) · [Partial receipt](evidence/case-e-partial-receipt.png) · [Catalogue stock](evidence/case-e-catalogue-stock-317.png)

## 0.3.0 critical browser scenario passed

Use a disposable file-backed store. Sign in as owner and open Sales and returns.
Add two copies of Paramount and one copy of Dotty. Add and remove an extra row
before checkout. Verify the PKR 700.00 cart, print the completed invoice, then return
one resellable Paramount copy. Verify a PKR 225.00 refund and find the filtered
movement from 18 to 19 copies. Restart the store. Stop it again, run the backup and
restore scripts and start against the restored file. The invoice, return and movement
must be visible after both launches. See evidence/v0.3.0.
