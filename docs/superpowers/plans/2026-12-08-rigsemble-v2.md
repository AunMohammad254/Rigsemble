# Rigsemble Version 2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn Rigsemble into a small working shop in one JavaFX app, with real compatibility checks, an owner side and clear examples of all four OOP pillars.

**Architecture:** Business packages stay free of JavaFX. Type-specific behaviour moves from `switch` statements into class hierarchies. `Build` may be incomplete, and each rule says which parts it needs. `Inventory` holds stock, and one lock covers every change to stock, orders and payment. Owner screens are extra `Navigator` screens that open only with a signed-in `OwnerSession`.

**Tech Stack:** As version 1: Java 25, JavaFX 25.0.5.1, SQLite JDBC 3.54.1.0, Angus Mail 2.0.5, JUnit 6.1.3. No new libraries. PBKDF2 comes with Java.

**Spec:** `docs/superpowers/specs/2026-12-08-rigsemble-v2-design.md`

## Global Constraints

- Java and JavaFX only, plus the libraries already in the POM.
- Paths are relative to `src/main/java/com/rigsemble/` (code) and `src/test/java/com/rigsemble/` (tests). Only `ui` and `Launcher` import `javafx.*`.
- Prefer a method on the class over a `switch` or `instanceof` on its type. Every class must do real work.
- Each class named in the spec's pillar table has a short class comment saying what it does, in plain words a student can repeat.
- Prices are whole PKR above 0. Stock is 0 or more. No card fields. Payment stays labelled "Test payment: no money is taken".
- No default owner password. The password is never stored or logged.
- Customer details are never logged.
- Database and email work runs off the JavaFX thread.
- Every screen works by keyboard and fits 1280 x 720 without cut-off text.
- Each task ends with `./mvnw -q test` passing and a commit. A version 1 test may change only where the spec changes behaviour; list each such test in the commit message.

## Review Focus

1. **Two PCs in the cart that share the last graphics card:** refused, naming the part. (Task 6)
2. **A version 1 database with a price the owner changed and an unfinished order:** both survive the update. (Task 5)
3. **The owner changes a price while a customer's build uses that part:** the builder shows the new price, the cart keeps the old one. (Task 12)
4. **Phone typed as `+92 300 1234567` at checkout and `03001234567` in "Find my order":** the order is found. (Task 9)
5. **The computer's clock is moved back during the 30-second sign-in wait:** the wait never becomes longer than 30 seconds. (Task 10)

## Sample catalog additions

Existing parts keep their ids, prices and order. New parts follow the existing ones of their type. Coolers are a new type, placed after CPU.

| Part | Id | Price | Details |
|---|---|---|---|
| DeepCool AK400 | `cool-ak400` | 9,500 | air, 155 mm, 220W, AM5 and LGA1700 |
| DeepCool AK620 | `cool-ak620` | 15,500 | air, 160 mm, 260W, AM5 and LGA1700 |
| DeepCool LE520 | `cool-le520` | 21,000 | liquid, 240 mm radiator, 220W, AM5 and LGA1700 |
| DeepCool LE720 | `cool-le720` | 29,500 | liquid, 360 mm radiator, 250W, AM5 and LGA1700 |
| Basic AM5 cooler (example) | `cool-basic` | 3,500 | air, 60 mm, 65W, AM5 only |
| ASUS Prime Z790-P D4 | `mb-z790-d4` | 64,000 | LGA1700, DDR4 |
| 32GB DDR4-3600 CL18 | `ram-32-d4` | 24,000 | DDR4, 32GB, score 60 |
| Compact case (example) | `case-compact` | 18,000 | 480x420 px, card 280 mm, cooler 150 mm, radiator 240 mm |

| Existing part | New details |
|---|---|
| RTX 4070 Super, RX 7800 XT, RTX 4090 | 244, 267 and 304 mm long |
| Lian Li O11 Vision | card 430 mm, cooler 174 mm, radiator 360 mm |
| NZXT H5 Flow | card 410 mm, cooler 170 mm, radiator 360 mm |
| Existing motherboards and memory | DDR5 |

Sources go in `docs/PART-SOURCES.md`: the makers' pages for the O11 Vision, H5 Flow (2024), RTX and RX cards, AK400 and LE series, and the retailer and review pages used for the AK620. Recheck each figure there before using it, and correct this table if a maker's page differs.

With these, the starter build costs 529,000. The cheapest compatible build costs 399,000.

---

### Task 1: Purposes, delivery and powered parts as classes

**Files:** Create `build/PurposeProfile`, `GamingProfile`, `ProgrammingProfile`, `EditingProfile`, `AiProfile`; `order/DeliveryMethod`, `StandardDelivery`, `ExpressDelivery`, `StorePickup`; `catalog/PoweredPart`. Remove `build/Purpose`, `order/Delivery`. Modify their users. Test: `build/PurposeProfileTest`, `order/DeliveryMethodTest`.

**Produces:**
- `abstract class PurposeProfile`: `label()`, `namePrefix()`, `final int score(Build)`, `protected abstract int hundredths(int gpu, int cpu, int memory)`; `static List<PurposeProfile> all()`, constants `GAMING`, `PROGRAMMING`, `EDITING`, `AI_ML`.
- `abstract class DeliveryMethod`: `code()` (`STANDARD`, `EXPRESS`, `PICKUP`, as stored today), `label()`, `note()`, `feePkr()`, `needsAddress()`, `cityProblem(String city): Optional<String>`; `static DeliveryMethod fromCode(String)`, `static List<DeliveryMethod> all()`.
- `abstract class PoweredPart extends Part` with `tdpW()`. `Part.powerDrawW()` returns 0; `PoweredPart` overrides it. `Cpu` and `Gpu` extend it.

- [ ] Write tests: starter scores stay 78, 84, 80 and 72. Express refuses Multan and accepts "lahore". Pickup needs no address. An unknown code throws `IllegalArgumentException`. `Build.drawW()` is the sum of `powerDrawW()` plus 110.
- [ ] See them fail, implement, and remove every `switch` on purpose or delivery. The UI looks and behaves as before.
- [ ] Commit `refactor: replace type switches with class hierarchies`.

### Task 2: Coolers and real measurements

**Files:** Create `catalog/Cooler`, `AirCooler`, `LiquidCooler`, `MemoryType`, `docs/PART-SOURCES.md`. Modify `Category` (add `COOLER("Cooler")` after `CPU`), `Gpu`, `Case`, `Motherboard`, `Memory`, `SampleCatalog`, `Part`, `Build`, `ui/Icons`, `ui/CaseLayout`. Test: `catalog/CoolerTest`, `SampleCatalogTest`.

**Produces:**
- `abstract class Cooler extends Part`: `coolingW()`, `sockets(): Set<Socket>`, `abstract boolean fits(Case)`, `abstract String sizeText()`.
- `AirCooler.heightMm()`, `LiquidCooler.radiatorMm()`, `Gpu.lengthMm()`, `Case.maxGpuMm()/maxCoolerMm()/maxRadiatorMm()`, `Motherboard.memoryType()`, `Memory.memoryType()`, `Build.cooler()`.
- `abstract Part withPrice(long)` on every part. `Part` refuses prices of 0 or less.

- [ ] Write tests: both tables above, every `withPrice` keeps all other fields, AK400 fits the O11 but not the compact case, and LE720 fits the H5 but not the compact case. The starter costs 529,000.
- [ ] See them fail and implement. Storage still writes version 1 tables, so `CatalogRepository` and `Database` get the new fields in this task's minimum form: new columns on new databases only. Task 5 adds the update from version 1.
- [ ] The cooler gets a rail row, option cards and a layout box at the CPU's old place. The CPU becomes a 46x46 box beside the memory that overlaps nothing in any case. Task 7 finishes the drawing.
- [ ] Commit `feat: add CPU coolers and part measurements`.

### Task 3: Incomplete builds and seven real checks

**Files:** Modify `build/Build`, `CompatibilityRule`, `CheckResult`, `Compatibility`, `SocketRule`, `PowerRule`, `MemoryRule`, `ClearanceRule`. Create `build/CoolerSocketRule`, `CoolingRule`, `CoolerSpaceRule`. Test: `build/BuildTest`, `CompatibilityTest`.

**Produces:**
- `Build.empty()`, `has(Category)`, `find(Category): Optional<Part>`, `without(Category)`, `isComplete()`, `missing(): List<Category>`. Typed getters throw `IllegalStateException` for a missing part.
- `abstract class CompatibilityRule`: `final CheckResult check(Build)` returns a waiting result if a needed part is missing, otherwise calls `protected abstract CheckResult test(Build)`; `protected abstract Set<Category> needs()`.
- `record CheckResult(State state, String message, Set<Category> parts)` with `State { PASSED, FAILED, WAITING }` and `ok()` for `PASSED`.
- `Compatibility.check` returns seven results in the spec's order. `isCompatible` needs a complete build with no failures.

- [ ] Write tests. For an empty build all seven are waiting, and with only a CPU the socket message is "Choose a motherboard to check this". Failures: DDR4 memory on the B650 flags both; the RTX 4090 (304 mm) in the compact case says "Graphics card is 304 mm long, the case fits 280 mm"; the basic cooler on the i7-14700K fails socket and cooling; AK400 on the i7-14700K says "Cooler handles 220W, the processor needs 253W"; AK400 and LE720 in the compact case fail cooler space. Each rule also has a passing case.
- [ ] See them fail, implement, and update callers so the app still runs with complete builds.
- [ ] Commit `feat: check memory, cooling and space for real`.

### Task 4: Estimates, advice and Auto-build for new builds

**Files:** Modify `build/PerformanceEstimator`, `Advisor`, `AutoBuilder`. Test: their existing tests.

**Produces:** `score(Build, PurposeProfile): OptionalInt` and `fps(Build): OptionalInt`, empty until the needed parts are chosen. `Advisor.advise` gives only advice whose parts are chosen. `AutoBuilder.find/cheapest(Catalog, Predicate<Part> available)`.

- [ ] Write tests: 399,000 finds a build and 398,999 doesn't. Unavailable parts are never used. Results match the brute-force check. Memory advice uses the real size and type, with no text for 64GB shown on other sizes.
- [ ] See them fail and implement. Skip combinations that are over budget or already conflict while searching, so 8 parts of each type finish within 2 seconds. Run it off the JavaFX thread.
- [ ] Commit `feat: estimate and auto-build with coolers`.

### Task 5: Database version 2 and stock

**Files:** Create `catalog/StockItem`, `catalog/Inventory`, `storage/UpgradeToV2`, `storage/InventoryRepository`. Modify `storage/Database`, `CatalogRepository`, `OrderRepository`. Test: `catalog/InventoryTest`, `storage/UpgradeTest` (with a real version 1 file made by version 1's code, kept in `src/test/resources`).

**Produces:**
- `StockItem`: `part()`, `quantity()`, `hidden()`, `take(int)`, `putBack(int)`, `setQuantity(int)`, `setHidden(boolean)`. `take` throws `IllegalStateException` rather than go below zero.
- `Inventory`: `item(String partId)`, `visibleCatalog()`, `isAvailable(Part)`, `shortages(Map<String, Integer>): List<Part>`.
- `InventoryRepository`: `load(): Inventory`, `save(StockItem)`, `add(Part, int quantity)`.

- [ ] Write inventory tests: stock can't go below zero, and the last visible part of a type can't be hidden.
- [ ] Write upgrade tests: orders, a changed price and an awaiting-payment order survive. A hand-added part is kept but hidden. A copy named `rigsemble-v1-backup.db` appears. A failure midway leaves version 1 untouched. Opening twice updates once. A version 3 file is refused.
- [ ] See them fail. Implement the copy with `VACUUM INTO`, and the update in one transaction. `orders` has to be rebuilt, because SQLite can't change its status check. Add `part_id` to `order_line_parts`, stock and hidden columns to `parts`, and an `owner` table.
- [ ] Commit `feat: upgrade the database and keep stock`.

### Task 6: Order steps and stock in orders

**Files:** Modify `order/OrderStatus`, `Order`, `OrderLine`, `DeliveryMethod`, `Cart`, `checkout/OrderService`, `storage/OrderRepository`. Create `order/OutOfStockException`. Test: `order/OrderTest`, `checkout/OrderServiceTest`.

**Produces:**
- `OrderStatus` adds `PACKED`, `SENT`, `DELIVERED`, `CANCELLED`, with `next(): Optional<OrderStatus>` and `canCancel()`.
- `Order.advanced()` and `Order.cancelled()` are the only ways to change a paid order, and throw `IllegalStateException` for a step that isn't allowed.
- `DeliveryMethod.statusLabel(OrderStatus)`: `StorePickup` says "Ready to collect" and "Collected".
- `Cart.partCounts(): Map<String, Integer>` and `OrderService.shortages(Cart)`, `advance(long)`, `cancel(long): CancelResult` (`RESTOCKED` or `RESTOCK_BY_HAND` for version 1 orders), `allOrders()`.

- [ ] Write tests: each allowed and refused step; two PCs sharing the last card are refused, naming it; stock falls once on approval and not on decline; a sold-out part stops payment before the gateway is called; approve, failed save, retry takes stock once; cancel puts it back once; a part with stock 1 can be bought once.
- [ ] See them fail and implement. Marking paid and taking stock is one transaction. Stock edits, orders and payment share one lock.
- [ ] Commit `feat: track orders and take stock`.

### Task 7: Empty case and coolers in 2D and 3D

**Files:** Modify `ui/CaseLayout`, `CaseView2D`, `CaseView3D`, `PcShapes`. Test: their existing tests.

- [ ] Write tests over every compatible build and every single-part build: boxes stay inside the case and don't overlap, except parts on the motherboard. Missing parts are dashed outlines that can still be clicked. An air cooler, a 240 mm and a 360 mm radiator are each drawn differently in 2D and 3D. An empty build uses the O11's size.
- [ ] See them fail and implement. A newly chosen part fades in over 400 ms, and reduced motion shows it at once.
- [ ] A new part without drawing sizes uses `1.22 x length in mm` for graphics cards, kept between 240 and 380 px, and defaults for other types.
- [ ] Look at snapshots of an empty case, one part, half the parts and each cooler type, in 2D and 3D. Commit `feat: draw parts as they are chosen`.

### Task 8: Builder that starts empty

**Files:** Modify `ui/AppState`, `BuilderScreen`, `SetupPanel`, `OptionsPanel`, `OptionCard`, `OptionBadge`, `SummaryPanel`, `SearchPalette`, `FinalBuildScreen`. Test: `ui/BuilderScreenTest`, `SearchPaletteTest`, `AppFlowTest`.

**Produces:** `AppState(Inventory)` starts with `Build.empty()` and CPU active. `AppState.refresh(Inventory)` updates parts in the current build and drops ones no longer visible.

- [ ] Write tests: the app opens with "Choose your first part"; "Start from a suggested PC" loads the starter from available parts; choosing a part moves on to the next missing type, and Remove clears one; waiting checks have no tick; "Review build" is off and lists the missing parts until all eight are chosen; out-of-stock options can't be chosen by mouse, keyboard or search; fps says "rough estimate".
- [ ] See them fail and implement. "Build another PC" starts with an empty case.
- [ ] Commit `feat: start from an empty case`.

### Task 9: Find my order

**Files:** Create `ui/FindOrderScreen`, `order/PhoneNumber`. Modify `ui/Screen`, `TopBar`, `order/CheckoutValidator`, `checkout/OrderService`. Test: `order/PhoneNumberTest`, `ui/FindOrderScreenTest`.

**Produces:** `PhoneNumber.parse(String): Optional<PhoneNumber>`, equal for every accepted style of the same number. `OrderService.findForCustomer(String orderNumber, String phone): Optional<Order>`.

- [ ] Write tests: `RS-000001`, `rs-1` and `1` all work with any phone style. A wrong number and a wrong phone give the same message, "We couldn't find an order with those details." Pickup wording is right. Leaving the screen clears it.
- [ ] See them fail, implement, commit `feat: let customers find an order`.

### Task 10: Owner sign-in

**Files:** Create `owner/OwnerAccount`, `owner/PasswordHash`, `owner/OwnerSession`, `storage/OwnerRepository`, `ui/OwnerSignInScreen`. Modify `ui/Screen`, `Navigator`, `TopBar`. Test: `owner/OwnerAccountTest`, `ui/OwnerSignInTest`.

**Produces:**
- `OwnerAccount`: `static create(char[])`, `signIn(char[], Instant): SignInResult` (`OK`, `WRONG`, `WAIT` with seconds). It holds the hash, wrong tries and wait time privately.
- `PasswordHash`: PBKDF2WithHmacSHA256, 600,000 rounds, 16-byte random salt, 32-byte hash, constant-time comparison.
- `OwnerSession.signIn/signOut/isSignedIn`. `Navigator.show` refuses screens marked `ownerOnly()` without one and shows sign-in instead.

- [ ] Write tests: 8 characters minimum and matching twice; the fifth wrong try starts a 30-second wait that survives a restart; a clock moved back never makes it longer; the right password resets the count; the stored file doesn't contain the password; no owner screen opens signed out; 10 minutes without mouse or keyboard signs out, using a test clock.
- [ ] See them fail and implement. Hash off the JavaFX thread. Clear password fields after every try.
- [ ] Commit `feat: add owner sign-in`.

### Task 11: Owner's orders

**Files:** Create `ui/OwnerOrdersScreen`, `ui/OwnerOrderDetails`, `ui/OwnerTabs`. Test: `ui/OwnerOrdersTest`.

- [ ] Write tests: newest first; unpaid and failed orders hidden unless filtered; search by number, name or phone; only the next step and Cancel are offered; Cancel asks first and reports restocking, or says to correct stock by hand; after each step "Find my order" shows the change; an empty list explains itself.
- [ ] See them fail, implement, and commit `feat: let the owner handle orders`.

### Task 12: Owner's parts

**Files:** Create `ui/OwnerPartsScreen`, `ui/PartForm` (abstract) with one subclass for each kind of part: `CpuForm`, `AirCoolerForm`, `LiquidCoolerForm`, `GpuForm`, `MotherboardForm`, `MemoryForm`, `StorageForm`, `PowerSupplyForm`, `CaseForm`. Test: `ui/OwnerPartsTest`, `ui/PartFormTest`.

**Produces:** `abstract class PartForm`: shared name, price and stock fields, `protected abstract List<Node> ownFields()`, `protected abstract Part createPart(...)`.

- [ ] Write tests: `235,000`, `0`, `-5` and `2.5` are refused as prices with the reason beside the field; stock accepts 0; a price change shows in the builder, while the cart and old orders keep theirs; a hidden part disappears from options, search and Auto-build; the last visible part of a type can't be hidden; a hidden version 1 part can be completed and shown; every kind of part can be added, chosen, drawn in 2D and 3D, and bought.
- [ ] See them fail, implement, and commit `feat: let the owner manage parts`.

### Task 13: OOP guide, README and final check

**Files:** Create `docs/OOP-GUIDE.md`, `docs/class-diagram.svg`. Modify `README.md`, `pom.xml` (version 2.0.0). Test: `OopGuideTest`.

- [ ] Write the guide: each pillar in plain words, two real examples with file links and short code, why it helps, the class diagram, a map of the packages, and 12 likely questions with short answers.
- [ ] `OopGuideTest` checks that every class and method the guide names exists, and that the named inheritance is real.
- [ ] Update the README: owner sign-in and password reset, stock, adding parts in the app instead of the database, the update from version 1 and its backup, and the spec's limits.
- [ ] Package the app. On a temporary data folder, go through all ten "Done when" items in the real window at 1280x720 and 1536x816, recording each result. Use a copy of a version 1 database for item 8.
- [ ] Commit `docs: add OOP guide and finish version 2`.
