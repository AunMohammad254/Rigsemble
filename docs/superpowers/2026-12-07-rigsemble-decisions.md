# Rigsemble: decisions made while building

Each was made by Claude during the build, with the reason and what it costs if it was wrong.

- OrderService lives in package `checkout`, not `order` — spec has payment/notify/storage depending on order — cost if wrong: one file move.
- controller installs the JDK — installer may need the owner's Windows approval — cost if wrong: none.
- MemoryRule and ClearanceRule always pass for now - handoff says they always pass with sample data and to keep them as rule objects - cost if wrong: add data fields later.
- in Task 5, "the first two throw on a paid order" means updated() and withStatus() - withEmailStatus must work on paid orders - cost if wrong: none.
- an order stores its own delivery fee - spec says later price changes must not alter saved orders - cost if wrong: one extra column.
- CheckoutDetails clears address and city for pickup - avoids storing unneeded personal data and unchecked text - cost if wrong: customer retypes address after switching back (UI keeps its own field text).
- OrderRepository.save refuses to change the status, details or lines of an order already stored as PAID - spec says a paid order can't be changed, and two app windows could race - cost if wrong: small extra check.
- run independent tasks in parallel - the owner asked for it, which overrides the skill's one-implementer rule - cost if wrong: merge work. Each parallel task has its own worktree and branch; the controller merges after review.
- Task 9 is dispatched without its startup/database step, which needs Tasks 6 and 8. That step (open database in background, sendWaitingEmails, StorageException screen with Try again) moves to Task 12 - cost if wrong: none if carried into the Task 12 dispatch.
- Task 8 starts before Task 7's fix round ends - it only uses the EmailSender interface, which that round does not change - cost if wrong: a small merge. Worktree wt8, branch task/8-payment, base 9d3bfef = f4261f8 + 164bedb.
- OrderService uses separate locks for paying and emailing, not one shared lock - a slow mail server at startup must not block a customer's payment - cost if wrong: none.
- email sent but saving SENT fails can lead to a second email - accepted, needs a crash or disk failure at that instant and a duplicate confirmation is harmless - cost if wrong: add a "sending" state later.
- Important 2 is fixed in Task 12 with one running instance per data folder (OS file lock taken before sendWaitingEmails) - it also closes every two-process payment race - cost if wrong: owner can't open two windows.
- Tasks 10, 11, 12 start on a snapshot of the unfinished Task 9 shell (owner asked for more parallel work) - controller rebases them onto the reviewed shell - cost if wrong: merge work.
- the Task 12 implementer also merges feat/first-version (f85f21c) into its branch - it knows RigsembleApp.fill and the lock, and the merge is reviewed with the fix - cost if wrong: redo one merge.
- replace it with a test of the real screen - the placeholder no longer exists - cost if wrong: none.
- Task 13's findings, the hand-check findings and the final review's findings go into ONE fix wave - avoids a second full round - cost if wrong: one larger re-review.
- emails that FAILED are retried once at each startup, changing the plan's "FAILED orders are not retried" - email settings are only read at startup, so a wrong password could otherwise never be recovered - cost if wrong: a permanently bad address is retried at each start.
- "declined to judge" items accepted as listed (abandoned checkout keeps its text until payment or closing; purpose and budget stay for the next customer; local database not encrypted; no log file) - outside the approved design - cost if wrong: small follow-up changes.
- park both - the catalog loader already refuses every bad price at startup, which is the only way prices enter the app, and the wording affects one screen reader phrase; changing code now would mean a new, untested package - cost if wrong: a two-line follow-up.

## Small items left open

- `Part` still accepts a negative price in code. The app refuses bad prices when it loads the catalog.
- One screen reader phrase on the final build screen says "compatibility problem" instead of "compatibility issue".

## Before real customers use it

- before a real gateway goes live, add a saved "payment outcome unknown" state or a gateway status lookup, checked before an order can be edited.
- for a real gateway: a plain "no answer" must also count as maybe charged.
