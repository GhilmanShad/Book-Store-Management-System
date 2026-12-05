# Manual system cases for the first build
Run these on disposable demo data and record actual outcomes.

A. Sign in as owner and create an employee. Sign in as that employee in a second browser. Search "hamida", check prices and stock, then request /owner. Expect access denied. Delete the employee in the owner browser. The next employee catalogue request should redirect to login. Creating another employee with the old username should not restore the old session.

B. Add two editions of the same title with different edition labels, prices and opening quantities. Search by title and verify both. Edit one price and verify the other edition is unaffected.

C. With 20 copies of an edition, sell three, return one on an eligible sale, place an order for ten and receive six. Expect stock of 17, 18, 18 and 24, with four still pending. Attempt to receive five more and confirm stock stays at 24.

D. Stop and restart the application in the same working directory. Confirm that the catalogue, original sale and supplier receipts survive. Restore a stopped-store backup into a fresh directory and check the same records.

E. Create a supplier, link an edition before ordering, and confirm there is no stock change. Order 400, receive 300 and verify 100 remain pending. Capture the employee catalogue, a counter transaction and the partial order after a successful Spring launch. Record actual outcomes against this release.
