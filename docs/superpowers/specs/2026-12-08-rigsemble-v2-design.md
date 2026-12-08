# Rigsemble version 2: design

Date: 2026-12-08
Status: approved by the owner on 2026-12-08

Items marked **(call)** were proposed by Claude, not requested by the owner. Change any of them.

## What it is

Version 2 turns Rigsemble from a demo of buying a PC into a small working shop in one JavaFX app. Customers build and order a PC. The owner signs in to the same app to handle orders, prices and stock.

It is a course project. The code must clearly show the four pillars of object-oriented programming.

## Rules from the teacher

- Java and JavaFX only. Any Java library may be used.
- All four OOP pillars are visible in the code.

## Goals

1. The owner sees every order placed in the app and can move it through to delivery.
2. Every check with a green tick is a real check.
3. Parts appear in the PC as the customer chooses them.
4. Each OOP pillar has clear examples that do real work, which the student can point to and explain.

## Not in this version

- A website, or orders from other computers. Everything happens on one computer.
- Real payments. The test payment stays.
- Customer accounts and passwords, saved or shared builds, product photos, benchmarks and returns. **(call)**

## What would make it a failure

- A customer can reach the owner's side without the password.
- An order is accepted for parts that are out of stock, or stock goes below zero.
- Updating from version 1 loses orders or changed prices.
- Classes exist only to show a pillar and do nothing useful.

## Approaches considered

| Approach | Trade-off |
|---|---|
| **One app with a private owner side (chosen)** | Simple to run, show and explain. Works on one computer only. |
| Customer app, owner app and Java server | Orders from other computers, but much more work and more to go wrong in a demonstration |
| Website with a Java server | Best for real customers, but the teacher doesn't allow it |

## Customer side

### Building

- The builder opens with an empty case outline and "Choose your first part". Parts appear as they are chosen. "Start from a suggested PC" loads today's starter build, and Auto-build still works. **(call)**
- Unchosen parts show as dashed outlines in the 2D picture and "Not chosen" in the list.
- Each part can be removed again.
- Checks run only when the parts they need are chosen. Others show "Choose a motherboard to check this", without a tick.
- "Review build" needs all eight parts. Until then, it says which are missing.
- The fps number is labelled "rough estimate".

### CPU coolers

A cooler becomes the eighth part, with at least three to choose from. It has a price and is drawn by its type in 2D and 3D.

### Checks

| Check | Passes when |
|---|---|
| Socket | CPU and motherboard sockets match (as now) |
| Power | The power supply is strong enough (as now, with the same formula) |
| Memory | Memory type (DDR4 or DDR5) matches the motherboard |
| Graphics card space | Card length is within the case's limit |
| Cooler socket | The cooler supports the CPU's socket |
| Cooling | The cooler's rated watts cover the CPU's |
| Cooler space | Air cooler height, or radiator size, is within the case's limit |

Measurements come from the makers' own pages, and their sources are listed in the project. Prices stay samples. The catalog also gains a DDR4 motherboard and memory kit, and two made-up parts named "(example)": a compact case and a basic AM5 cooler. They let every check be shown failing without inventing measurements for real products. **(call)**

### Stock

- Options show "Out of stock" and can't be chosen when stock is 0.
- Stock is checked when adding to the cart, changing a quantity, continuing to payment and paying. All PCs in the cart are counted together, so two PCs can't share the last graphics card.
- Stock goes down only when payment is approved, in the same database step that marks the order as paid.
- If a part sold out before payment, the customer is told which one and nothing is charged.

### Finding an order

"Find my order" in the top bar asks for the order number and the phone number used. It shows the status, items, delivery and total. Wrong details give one message that doesn't reveal which part was wrong.

## Owner side

### Signing in

- "Owner" in the top bar opens the sign-in screen. The first time, it asks for a new password of at least 8 characters, typed twice. There is no default password.
- The password is never stored, only a salted PBKDF2 hash.
- After 5 wrong tries, sign-in waits 30 seconds, including after a restart.
- The owner is signed out by "Sign out", by closing the app, or after 10 minutes without use. **(call)**
- A forgotten password can't be recovered. The README explains how to reset it, which needs access to the computer's files.

### Orders

A list with the newest first, a status filter and search by order number, name or phone. Opening an order shows everything the customer entered and the next step.

```
Awaiting payment -> Paid -> Packed -> Sent -> Delivered
                      |        |
                      +--------+--> Cancelled (stock goes back)
```

- For store pickup, "Sent" reads "Ready to collect" and "Delivered" reads "Collected".
- Orders with a declined payment show as "Payment failed". They and orders awaiting payment can only be viewed, because the customer may still pay. The list hides both unless the filter asks for them.
- Only the next step and Cancel are offered. Steps can't be skipped or undone. Cancel asks first.
- Customer details, items and prices in a paid order still can't be changed.

### Parts

A table of all parts, with filters by type. The owner can:

- change the price and stock
- hide a part from customers, or show it again. Parts are never deleted, so old orders stay correct.
- add a part, with a form that asks only for what that type needs

Prices must be whole numbers above 0, and stock 0 or more. Mistakes are shown beside the field. The app refuses to hide the last visible part of a type. Changes apply to customers at once, except that builds already in the cart keep their price. **(call)**

A new part is drawn using its measurements, so it needs no pictures.

## The four pillars

| Pillar | Where it shows | What it does |
|---|---|---|
| **Encapsulation** | `Order`, `Cart`, `StockItem`, `OwnerAccount` | Private fields that change only through methods that enforce the rules. Stock can't go below zero, and an order can't skip a step. |
| **Abstraction** | `Part`, `CompatibilityRule`, `PurposeProfile`, `DeliveryMethod`, `PaymentGateway`, `EmailSender` | The rest of the app uses what these promise, without knowing how they work. |
| **Inheritance** | `Part` -> `PoweredPart` -> `Cpu`, `Gpu`; `Part` -> `Cooler` -> `AirCooler`, `LiquidCooler`; `Part` -> the other types | Shared fields and behaviour are written once. |
| **Polymorphism** | `rule.check(build)`, `part.powerDrawW()`, `cooler.fits(pcCase)`, `profile.score(build)`, `delivery.statusLabel(status)` | One call behaves differently for each class, with no `switch` on the type. |

Changes to today's code:

- `PurposeProfile` is an abstract class with `GamingProfile`, `ProgrammingProfile`, `EditingProfile` and `AiProfile`. It replaces the `switch` in `PerformanceEstimator`. Scores don't change.
- `DeliveryMethod` is an abstract class with `StandardDelivery`, `ExpressDelivery` and `StorePickup`. Each knows its fee, its address rules and its status wording.
- `PoweredPart` holds the watts shared by `Cpu` and `Gpu`. The power rule adds up `powerDrawW()` for all parts, plus the same fixed allowance as now.
- Each new check is its own `CompatibilityRule`.

`docs/OOP-GUIDE.md` explains each pillar in plain language with real examples from the code, a class diagram, and questions a teacher might ask with short answers.

## Data

- The database moves to version 2. Before updating, the app saves a copy of the old file beside it. The update is one transaction, so it either finishes or changes nothing.
- Orders, changed prices and parts from version 1 are kept. Existing sample parts get their new measurements and a stock of 10. Coolers and the other new sample parts are added. **(call)**
- A part the owner added to version 1 by hand has no measurements, so it is hidden until the owner fills them in.
- New orders also store part ids, so that cancelling returns the right stock. Version 1 orders don't have them, so cancelling one says that stock must be corrected by hand.

## Limits to know about

- Customer details aren't encrypted on the computer. The owner password protects the app's screens, not the files.
- Orders exist only on the computer where the app runs.

## Done when

1. A new user goes from an empty case to a paid test order, and every part appears as it is chosen.
2. Each of the seven checks can be shown passing and failing with parts in the catalog.
3. The owner sets a password, signs in, finds that order and moves it to Delivered. "Find my order" shows each change.
4. A part with stock 1 can be bought once, then shows "Out of stock". Cancelling that order makes it available again.
5. Changing a price changes it for the next customer, but not in old orders.
6. Each kind of part can be added through the form, shown in 2D and 3D, and bought.
7. Five wrong passwords cause a wait, and no owner screen opens without signing in.
8. A copy of a version 1 database opens with its orders and prices intact.
9. Version 1's tests still pass, apart from those changed on purpose, which are listed.
10. The OOP guide's examples all match the code.

## Left to the builder

Exact class details beyond those named, table layouts, form layout within the existing theme, and how coolers are drawn.
