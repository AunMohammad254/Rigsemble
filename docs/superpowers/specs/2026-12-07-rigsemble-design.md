# Rigsemble: design

Date: 2026-12-07
Status: approved by the owner on 2026-12-07

Items marked **(call)** were proposed by Claude, not requested by the owner. Change any of them.

## What it is

Rigsemble is a desktop PC builder and store, written in Java with JavaFX. A customer picks parts and sees each one in a virtual PC, reviews the finished build in 2D or 3D, adds it to the cart, checks out, pays through a mock payment step and gets a confirmation email.

The visual builder is what makes it special: the picture of the PC is the main control, not decoration.

## Goals

1. The whole journey works from builder to confirmation email.
2. Every part change shows in the PC immediately.
3. A real payment gateway is the only unfinished piece, and it can be added without rewriting checkout.

## Not in the first version

- Marketplace, Compare and Dashboard. The final design has no screens for them, so their menu links, "Save to dashboard" and marketplace search results are left out. **(call)**
- Customer accounts, an admin screen, stock levels and order tracking. **(call)**
- The mobile layout (3b), because this is a desktop app.
- Real prices. The sample PKR prices stay and are labelled as samples.

## What would make it a failure

- The PC picture doesn't match the selected parts.
- A build with a known conflict can be bought.
- An order is marked paid when payment failed, or is created twice.
- The app asks for real card details while payment is a mock.

## Approaches considered

| Approach | Trade-off |
|---|---|
| Website with a Java backend | Easiest for customers to reach and closest to the original handoff, but needs TypeScript as well as Java |
| **JavaFX desktop app with a local database (chosen)** | All Java and runs on its own, but customers must install it and there is no mobile version |
| JavaFX app with a separate Java server | Ready for real sales, but adds a server before there is a gateway to connect |

The owner chose a JavaFX desktop app over the website. Using a local database instead of a server now is a **(call)**.

## Customer journey

```
Builder -> Final build (2D/3D) -> Cart -> Checkout -> Payment (mock) -> Confirmation + email
   ^              |                                        |
   +--- Edit -----+                     declined: retry or go back to checkout
```

### 1. Builder

Follow section 3a of the handoff in `docs/design-handoff/`: layout, sizes, colours, states, sample data, rules and formulas. The differences are:

- The name is Rigsemble everywhere, and "Auto-architect" becomes "Auto-build". **(call)**
- It opens with the sample starter build from the prototype, not an empty case. **(call)**
- The RTX 4090 shows three fans, as the handoff recommends.
- The main button is "Review build", which opens the final build screen.
- Search (Ctrl+K) finds PC parts only.
- If no compatible build fits the budget, Auto-build keeps the current build and says so. The cheapest compatible sample build is PKR 403,500, but the slider starts at PKR 150,000, so this will happen.

The window opens at 1360 x 900 and can shrink to 1280 x 720, with columns scrolling when needed. **(call)**

### 2. Final build

```
+--------------------------------------------------------------+
| < Edit build         Vanguard Pro              [ 2D | 3D ]   |
|                                        | Parts and prices    |
|        finished PC                     | Compatibility       |
|        3D: drag to rotate,             | Estimated fps       |
|        scroll to zoom, Reset           | Total               |
|                                        | [ Add to cart ]     |
+--------------------------------------------------------------+
```

- 2D reuses the builder's picture without editing.
- 3D uses simple shapes (boxes, cylinders) in the same positions and proportions. Detailed models can replace them later.
- "Add to cart" is disabled while there is a conflict, with the reason beside it. **(call)**
- If the computer can't show 3D, the 3D option is disabled and 2D still works.

### 3. Cart

The slide-in cart from the handoff. Each build shows its name, parts and price, with quantity and Remove. A build in the cart is a copy, so later builder changes don't alter it. The cart empties when the app closes. **(call)**

### 4. Checkout

A full screen instead of the handoff's small dialog, because it needs more fields. **(call)**

- Contact: full name, email, phone.
- Delivery: Standard (free), Express (PKR 1,500; Lahore, Karachi and Islamabad only) or Store pickup (free).
- Address and city, not required for pickup.
- Order summary with delivery fee and total.

Errors appear beside the field. "Continue to payment" saves the order as awaiting payment.

### 5. Payment (mock)

- Clearly labelled "Test payment: no money is taken".
- The tester chooses Approve, Decline or Connection problem. There are no card fields. **(call)**
- A short processing state blocks double clicks.
- Approve marks the order paid and empties the cart. Decline and Connection problem keep the cart and the same order, and allow another try.

### 6. Confirmation and email

The screen shows the order number (such as `RS-000001`), items, delivery and total. The email contains the same information, in HTML and plain text, and says that the payment was a test.

- The email is sent in the background only after payment is approved.
- With email account settings, it is really sent over SMTP. Without them, it is saved as an `.eml` file in an outbox folder, and the screen says so. **(call)**
- If sending fails, the order stays paid and the screen offers "Resend email".

## Structure

| Part | Responsibility | Depends on |
|---|---|---|
| `catalog` | Parts: abstract `Part` with `Cpu`, `Gpu`, `Motherboard`, `Memory`, `Storage`, `PowerSupply`, `Case` | nothing |
| `build` | `Build`, `CompatibilityRule` (`SocketRule`, `PowerRule`, `MemoryRule`, `ClearanceRule`), performance estimates, advisor, Auto-build | `catalog` |
| `order` | `Cart`, `Order`, `OrderStatus`, checkout rules | `build` |
| `payment` | `PaymentGateway` interface and `MockPaymentGateway` | `order` |
| `notify` | `EmailSender` interface, with SMTP and outbox versions | `order` |
| `storage` | Saves orders and reads the catalog | `catalog`, `order` |
| `ui` | JavaFX screens, 2D and 3D views | all of the above |

Rules, prices and order logic contain no JavaFX code, so they can be tested without opening a window. One layout model gives part positions and sizes to both the 2D and 3D views, so they can't disagree.

`PaymentGateway` takes an order reference and amount, and returns approved, declined or unavailable. Payment, email and database work run off the JavaFX thread so the window never freezes.

## Data

- Prices are whole PKR numbers, never decimals.
- The catalog and orders live in one SQLite file in the user's app data folder. The sample catalog is added on first run.
- An order stores its own copy of part names and prices, so later price changes don't alter it.
- Order status is `AWAITING_PAYMENT`, `PAID` or `PAYMENT_FAILED`. Decline sets `PAYMENT_FAILED`; a connection problem leaves `AWAITING_PAYMENT`. Either can be retried. Going back to checkout or the cart updates the same unpaid order instead of creating another. A paid order can't be changed or paid again.
- Email status is separate: `NOT_SENT`, `SENT`, `SAVED_TO_OUTBOX` or `FAILED`.
- Email settings come from a local config file that is never committed or bundled with the app.

## Tools (call)

- Java 25 (current long-term release) and the matching stable JavaFX 25.
- Maven, through its wrapper, so Maven doesn't need a separate install.
- SQLite JDBC, Angus Mail for email, and JUnit for tests. Use stable releases, not previews.
- JavaFX CSS for the theme. Inter font and Phosphor icons are bundled, so the app looks right offline.

No Java installation was found on the owner's computer, so Java must be installed first.

## Limits to know about

**A real gateway will probably need a small server.** Secret payment keys can't be safely stored in an app installed on customers' computers, and neither can a shared email password. The mock and an email account on the owner's own computer are fine for now. Before real customers use the app, payment confirmation and email should move to a server behind the same two interfaces.

## Done when

1. A tester can go from builder to confirmation without help, and the email arrives or appears in the outbox.
2. The starter build totals PKR 519,500 and has no conflicts.
3. An Intel CPU on the AM5 board highlights both parts and can't be added to the cart.
4. An RTX 4090 with the Ryzen 7 7800X3D and 750W PSU reports that at least 950W is needed. Switching to 1000W clears it.
5. An RTX 4090 with the Core i7-14700K still conflicts at 1000W, because it needs 1100W.
6. With the budget slider at PKR 410,000 Auto-build finds a build, and at PKR 400,000 it reports none.
7. Changing the GPU, PSU or case changes its size in both 2D and 3D.
8. Declining a payment and then approving it leaves one paid order and sends one email.
9. An email failure leaves the order paid and can be retried.
10. Automated tests cover the rules, formulas, totals, order states and payment results.

## Left to the builder

Class details beyond the structure above, animation technique, 3D lighting and materials, database tables, email layout within the theme, and exact library versions.
