# Rigsemble Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a JavaFX desktop app where a customer assembles a PC visually, reviews it in 2D or 3D, checks out, makes a mock payment and gets a confirmation email.

**Architecture:** Plain Java packages hold parts, rules, orders, payment, email and storage, with no JavaFX imports. `OrderService` coordinates checkout. The `ui` package draws everything, and one `CaseLayout` supplies positions to both the 2D and 3D views.

**Tech Stack:** Java 25, JavaFX 25.0.5.1, Maven wrapper 3.3.4 (Maven 3.10.2), SQLite JDBC 3.54.1.0, Angus Mail 2.0.5, JUnit 6.1.3, GreenMail 2.1.17 (tests only), slf4j-nop 2.0.20. Plugins: javafx-maven 0.0.8, surefire 3.6.1, compiler 3.16.0.

**Spec:** `docs/superpowers/specs/2026-12-07-rigsemble-design.md`
**Design reference:** `docs/design-handoff/README.md` ("the handoff") and the prototype beside it. Use section 3a only.

## Global Constraints

- Base package `com.rigsemble`. Paths below are relative to `src/main/java/com/rigsemble/` (code) and `src/test/java/com/rigsemble/` (tests).
- Only `ui` and `Launcher` may import `javafx.*`.
- Prices are whole PKR numbers in `long`. Format: `"PKR " + String.format(Locale.US, "%,d", n)`.
- The product name is "Rigsemble" everywhere. "PC Architect" must not appear in the app.
- Prices are labelled "Sample prices". Payment is labelled "Test payment: no money is taken".
- No card fields anywhere.
- Payment, email and database work never run on the JavaFX thread.
- Window: opens at 1360 x 900, minimum 1280 x 720.
- Email settings are never committed or bundled.
- Each task ends with `./mvnw -q test` passing, then a commit.

## Review Focus

1. **Names with `<`, `&`, Urdu text or line breaks:** shown exactly in the email, never breaking its HTML or headers. (Task 7)
2. **App closed after payment but before the email goes out:** the email is sent on next launch, once. (Task 8)
3. **Windows set to a region with different digits or separators:** prices still read `PKR 519,500`. (Task 2)
4. **Phone numbers typed as `0300 1234567`, `0300-1234567` or `+92 300 1234567`:** all accepted. (Task 5)
5. **Database file locked or unreadable:** a clear message appears instead of a crash or silent loss. (Tasks 6 and 9)

## Downloads this plan makes

| What | Source | Used in |
|---|---|---|
| Temurin JDK 25 (25.0.5.102), installed on the computer | winget `EclipseAdoptium.Temurin.25.JDK` | Task 1 |
| Maven and the libraries above | Maven Central | Task 1 |
| Inter font files (Regular, Medium) and licence | github.com/rsms/inter releases | Task 9 |
| Phosphor icons 2.1.1 (only those used) and licence | github.com/phosphor-icons/core | Task 9 |

## Files

| Package | Files |
|---|---|
| root | `Launcher`, `Money`, `AppPaths` |
| `catalog` | `Part`, `Cpu`, `Gpu`, `Motherboard`, `Memory`, `Storage`, `PowerSupply`, `Case`, `Category`, `Socket`, `Catalog`, `SampleCatalog` |
| `build` | `Build`, `CompatibilityRule`, `SocketRule`, `PowerRule`, `MemoryRule`, `ClearanceRule`, `CheckResult`, `Compatibility`, `Purpose`, `PerformanceEstimator`, `Advisor`, `Advice`, `AutoBuilder` |
| `order` | `Cart`, `CartLine`, `Delivery`, `CheckoutDetails`, `CheckoutValidator`, `Order`, `OrderLine`, `OrderStatus`, `EmailStatus` |
| `checkout` | `OrderService` |
| `payment` | `PaymentGateway`, `PaymentResult`, `MockPaymentGateway` |
| `notify` | `EmailSender`, `OrderEmail`, `SmtpEmailSender`, `OutboxEmailSender`, `EmailSettings` |
| `storage` | `Database`, `CatalogRepository`, `OrderRepository`, `StorageException` |
| `ui` | `RigsembleApp`, `AppState`, `Navigator`, `TopBar`, `Toast`, `Icons`, `CaseLayout`, `CaseView2D`, `CaseView3D`, `BuilderScreen`, `OptionsPanel`, `SummaryPanel`, `SearchPalette`, `FinalBuildScreen`, `CartPanel`, `CheckoutScreen`, `PaymentScreen`, `ConfirmationScreen` |

---

### Task 1: Java, project and an empty window

**Files:** Create `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`, `.gitignore`, `Launcher.java`, `ui/RigsembleApp.java`. Test: `ui/FxTest.java`, `ui/RigsembleAppTest.java`.

**Produces:** `FxTest.onFx(Callable<T>): T`, which starts JavaFX once, runs on its thread and rethrows failures. `RigsembleApp.createScene(): Scene`.

- [ ] Install Java: `winget install --id EclipseAdoptium.Temurin.25.JDK --exact`. In a new shell, `java -version` shows 25.
- [ ] Run `git init` and work on branch `feat/first-version`. `.gitignore` covers `target/`, `*.db`, `outbox/` and `email.properties`.
- [ ] Create the POM with the pinned versions, `maven.compiler.release` 25 and UTF-8. Set up `javafx:run` with main class `com.rigsemble.Launcher`, and `--enable-native-access=ALL-UNNAMED` for tests.
- [ ] Write test `sceneOpensAtDesignSize`: width is 1360 and height is 900. Run it and see it fail.
- [ ] Implement. `Launcher.main` calls `Application.launch(RigsembleApp.class)` and doesn't extend `Application`, so it also runs from the classpath. Title is "Rigsemble".
- [ ] `./mvnw -q test` passes, and `./mvnw javafx:run` opens the window. Commit `chore: set up JavaFX project`.

### Task 2: Parts and sample catalog

**Files:** Create the `catalog` package and `Money.java`. Test: `catalog/SampleCatalogTest.java`, `MoneyTest.java`.

**Produces:**
- `Category { CPU, GPU, MOTHERBOARD, MEMORY, STORAGE, PSU, CASE }` with `label()`: Processor, Graphics, Motherboard, Memory, Storage, Power, Case.
- `abstract class Part`: `id()`, `name()`, `shortName()`, `spec()`, `pricePkr(): long`, `category()`.
- Extra fields: `Cpu.socket/tdpW/score`, `Gpu.tdpW/score/lengthPx/heightPx/fans`, `Motherboard.socket`, `Memory.capacityGb/score`, `PowerSupply.watts/widthPx`, `Case.widthPx/heightPx/glass`.
- `Catalog(List<Part>)`: `parts(Category)`, `all()`, `byId(String)`. `SampleCatalog.create(): Catalog`.
- `Money.format(long): String`

- [ ] Write tests:

```java
assertEquals(List.of(3, 3, 2, 2, 2, 2, 2),
    Arrays.stream(Category.values()).map(c -> catalog.parts(c).size()).toList());
assertEquals(585_000, catalog.byId("gpu-rtx-4090").pricePkr());
// with Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab")), restored afterwards
assertEquals("PKR 519,500", Money.format(519_500));
```

- [ ] Run them and see them fail. Implement with names, specs, prices and scores from the prototype's `P` object, in its order.
- [ ] IDs: `cpu-7800x3d`, `cpu-7600`, `cpu-14700k`, `gpu-rtx-4070s`, `gpu-rx-7800xt`, `gpu-rtx-4090`, `mb-b650`, `mb-z790`, `ram-32`, `ram-64`, `ssd-990pro`, `ssd-sn770`, `psu-750`, `psu-1000`, `case-o11`, `case-h5`.
- [ ] Drawing sizes: GPUs 300x40, 322x46 and 372x60 with 2, 2 and 3 fans. PSUs 150 and 190. Cases 600x460 (glass) and 500x430.
- [ ] Tests pass. Commit `feat: add parts catalog`.

### Task 3: Builds and compatibility

**Files:** Create `build/Build.java`, the four rules, `CompatibilityRule`, `CheckResult`, `Compatibility`. Test: `build/CompatibilityTest.java`.

**Produces:**
- Immutable `Build`: `starter(Catalog)`, `with(Part): Build`, `part(Category): Part`, typed getters `cpu()`, `gpu()`, `motherboard()`, `memory()`, `storage()`, `psu()`, `pcCase()`, `parts(): List<Part>`, `totalPkr(): long`, `drawW(): int`.
- `CompatibilityRule.check(Build): CheckResult`; `record CheckResult(boolean ok, String message, Set<Category> parts)`.
- `Compatibility.check(Build): List<CheckResult>` (always four, in order socket, power, memory, clearance); `issues(Build)`; `isCompatible(Build)`; `static requiredWatts(int drawW): int`.

- [ ] Write tests:

```java
assertEquals(519_500, starter.totalPkr());
assertTrue(compat.isCompatible(starter));
var intel = compat.issues(starter.with(part("cpu-14700k")));
assertEquals(Set.of(CPU, MOTHERBOARD), intel.getFirst().parts());
assertEquals("Socket mismatch: Core i7-14700K is LGA1700, board is AM5", intel.getFirst().message());
var big = starter.with(part("gpu-rtx-4090"));
assertEquals("PSU under-spec: 680W draw needs ≥950W with transient headroom", compat.issues(big).getFirst().message());
assertTrue(compat.isCompatible(big.with(part("psu-1000"))));
var max = big.with(part("cpu-14700k")).with(part("mb-z790")).with(part("psu-1000"));
assertEquals(1100, Compatibility.requiredWatts(max.drawW()));
assertFalse(compat.isCompatible(max));
```

- [ ] Run them and see them fail. Implement: draw is `cpu + gpu + 110`. Required is draw x 1.35 rounded up to the next 50, in integer maths: `Math.ceilDiv(drawW * 135, 5000) * 50`. Passing messages come from the prototype's `checks`.
- [ ] Tests pass. Commit `feat: add compatibility rules`.

### Task 4: Estimates, advice and Auto-build

**Files:** Create the rest of `build`. Test: `build/PerformanceEstimatorTest.java`, `build/AutoBuilderTest.java`.

**Produces:**
- `Purpose { GAMING, PROGRAMMING, EDITING, AI_ML }` with `label()`.
- `PerformanceEstimator`: `score(Build, Purpose): int`, `fps(Build): int`, `grade(int): String`, `buildName(Build, Purpose): String`.
- `Advisor.advise(Build): List<Advice>` (three items); `record Advice(String title, String text)`.
- `AutoBuilder.find(Catalog, Purpose, long budgetPkr): Optional<Build>`.

- [ ] Write tests. The starter scores 78, 84, 80 and 72 in purpose order, with 135 fps and the name "Vanguard Pro". Grades change at 90, 75 and 60. A 410,000 budget returns the 403,500 build, and 400,000 returns empty. For every purpose, a result at 1,200,000 is compatible and within budget.
- [ ] Run them and see them fail. Implement the handoff's formulas, the prototype's naming and advisor text, and a search of all combinations: highest score wins, then lowest price.
- [ ] Tests pass. Commit `feat: add estimates and auto-build`.

### Task 5: Cart, orders and checkout checks

**Files:** Create `order/*`. Test: `order/CartTest.java`, `order/CheckoutValidatorTest.java`, `order/OrderTest.java`.

**Produces:**
- `Cart`: `add(String name, Build)`, `setQuantity(UUID lineId, int)`, `remove(UUID)`, `lines()`, `itemCount()`, `subtotalPkr()`, `clear()`. `add` throws `IllegalArgumentException` for an incompatible build. Quantity is 1 to 10.
- `Delivery { STANDARD(0), EXPRESS(1500), PICKUP(0) }` with `feePkr()`, `label()`, `note()`.
- `record CheckoutDetails(String fullName, String email, String phone, Delivery delivery, String address, String city)`, trimmed on creation.
- `CheckoutValidator.validate(CheckoutDetails): Map<Field, String>`, empty when valid; `Field { FULL_NAME, EMAIL, PHONE, ADDRESS, CITY }`.
- `record OrderLine(String name, List<String> partNames, long unitPricePkr, int quantity)`.
- `Order`: `id(): long`, `number()` (`"RS-%06d"`), `details()`, `lines()`, `totalPkr()`, `status()`, `emailStatus()`, `createdAt(): Instant`, `updated(details, lines)`, `withStatus(...)`, `withEmailStatus(...)`. The first two throw `IllegalStateException` on a paid order.

- [ ] Write cart tests: an incompatible build is refused, changing the builder's build leaves the cart line alone, and quantity 2 doubles the subtotal.
- [ ] Write validator tests: pickup needs no address. Express accepts "lahore" and rejects "Multan". All three phone styles from Review Focus 4 pass and `12345` fails. `a@b` and an email containing a line break fail.
- [ ] Write order tests: ID 1 is `RS-000001`, Express adds 1,500, and a paid order can't change.
- [ ] Run them and see them fail, implement, then see them pass. For phones, remove spaces and hyphens, then match `(\+92|0)3\d{9}`. Commit `feat: add cart and orders`.

### Task 6: Storage

**Files:** Create `storage/*`, `AppPaths.java`. Test: `storage/StorageTest.java` (uses `@TempDir`).

**Produces:**
- `AppPaths.defaultDir()`: `%APPDATA%\Rigsemble`, or `~/.rigsemble` elsewhere.
- `Database.open(Path file): Database` creates tables and adds the sample catalog when empty.
- `CatalogRepository.load(): Catalog`.
- `OrderRepository`: `create(CheckoutDetails, List<OrderLine>): Order`, `save(Order)`, `find(long): Optional<Order>`, `awaitingEmail(): List<Order>` (paid and `NOT_SENT`).
- Every SQL failure becomes an unchecked `StorageException`.

- [ ] Write tests: a reopened database doesn't duplicate parts. An order survives reopening with Urdu text and an apostrophe in the name. Changing a catalog price doesn't change a saved order. Opening a file of random bytes throws `StorageException`.
- [ ] Run them and see them fail. Implement with tables `parts`, `orders` and `order_lines`, prepared statements, a transaction for each save, foreign keys on and `busy_timeout` 3000.
- [ ] Tests pass. Commit `feat: save catalog and orders`.

### Task 7: Confirmation email

**Files:** Create `notify/*`. Test: `notify/OrderEmailTest.java`, `notify/EmailSenderTest.java`.

**Produces:**
- `EmailSender.send(Order): EmailStatus`, which returns `SENT` or `SAVED_TO_OUTBOX` and throws `IOException` on failure.
- `OrderEmail.create(Order, Session, String from): MimeMessage`, with plain text and HTML versions in UTF-8.
- `EmailSettings.load(Path): Optional<EmailSettings>` reads `email.properties`: `host`, `port`, `username`, `password`, `from`, `security` (`starttls`, `ssl` or `none`). `none` is accepted only for localhost.
- `EmailSender.from(Optional<EmailSettings>, Path outboxDir)` picks the SMTP or outbox version.

- [ ] Write tests: subject is `Rigsemble order RS-000001 confirmed`. Both versions contain the number, parts, delivery, total and "Test payment: no money is taken". The name `<b>Ali & عائشہ` is escaped in HTML and exact in plain text. GreenMail receives one message. A closed port throws `IOException`. The outbox writes `RS-000001.eml`.
- [ ] Run them and see them fail. Implement with 10-second connection and read timeouts, and certificate checks on. With `starttls`, require encryption. Never log the password.
- [ ] Tests pass. Commit `feat: add confirmation email`.

### Task 8: Payment and order flow

**Files:** Create `payment/*`, `checkout/OrderService.java`. Test: `checkout/OrderServiceTest.java`.

**Produces:**
- `PaymentGateway.pay(String orderNumber, long amountPkr): PaymentResult`; `PaymentResult { APPROVED, DECLINED, UNAVAILABLE }`.
- `MockPaymentGateway(Duration delay)` with `setNextResult(PaymentResult)`.
- `OrderService(OrderRepository, PaymentGateway, EmailSender)`:
  - `submit(OptionalLong existingId, Cart, CheckoutDetails): Order` updates the existing unpaid order, or creates one.
  - `pay(long orderId): Order`
  - `sendEmail(long orderId): Order` does nothing if the email was already sent or saved.
  - `sendWaitingEmails()`

- [ ] Write tests:
  - `declineThenApproveLeavesOnePaidOrder`: one order row, status `PAID`, and one email after `sendEmail` is called twice.
  - `connectionProblemStaysAwaiting`, including when the gateway throws.
  - `paidOrderIsNotChargedAgain`: a second `pay` returns the order without calling the gateway.
  - `resubmitUpdatesSameOrder`: same ID with new details.
  - `emailFailureKeepsOrderPaid`: email status is `FAILED`, then `SENT` after a retry.
  - `waitingEmailIsSentAfterRestart`: sent once across two `sendWaitingEmails` calls.
- [ ] Run them and see them fail. Implement with `pay` and `sendEmail` synchronized. `sendEmail` refuses unpaid orders.
- [ ] Tests pass. Commit `feat: add mock payment and order flow`.

### Task 9: Theme, app shell and 2D PC

**Files:** Create `ui/AppState`, `Navigator`, `TopBar`, `Toast`, `Icons`, `CaseLayout`, `CaseView2D`, `src/main/resources/{theme.css,fonts/,icons/,licenses/}`. Modify `RigsembleApp`. Test: `ui/CaseLayoutTest.java`, `ui/CaseView2DTest.java`, `ui/AppStateTest.java`.

**Produces:**
- `AppState`: properties `build`, `purpose`, `budgetPkr`, `activeCategory`; `cart()`; `currentOrderId(): OptionalLong`; `runAsync(Callable<T>, Consumer<T> onSuccess, Consumer<Throwable> onError)`, with callbacks on the JavaFX thread.
- `Navigator.show(Screen)`; `Screen { BUILDER, FINAL_BUILD, CHECKOUT, PAYMENT, CONFIRMATION }`.
- `CaseLayout.of(Build): CaseLayout` with `width()`, `height()`, `box(Category): Box`, `intake(): Box`, `gpuFans(): int`; `record Box(double x, double y, double w, double h)`.
- `CaseView2D(AppState, boolean interactive)`; `Toast.show(String message)`.

- [ ] Write layout tests: the 4090 box is 372x60, the PSU is 150 then 190 wide, and the case changes between 600x460 and 500x430. For all 288 builds, every box stays inside the case and the GPU doesn't overlap the PSU or front fans.
- [ ] Write view tests: firing the GPU button sets `activeCategory`. An Intel CPU on the AM5 board puts style class `conflict` on both parts. The 4090 shows three fans. Accessible text reads like "Graphics: GeForce RTX 4090, change".
- [ ] Write the state test: `runAsync` work runs off the JavaFX thread, and errors reach `onError`.
- [ ] Run them and see them fail. Implement `CaseLayout` using the handoff's percentages. **Exception:** the prototype's 4090 overlaps the front fans by 37px in the H5 case, so the fan area's left edge is `max(74% of width, GPU right edge + 8)`, with its right edge fixed at 96%.
- [ ] Implement `theme.css` from the handoff tokens, with the OKLCH colours converted: ground `#010102`, inner frame `#030408`, side panels `#04050b`, conflict `#f98b6f`, success `#71d6a3`. Primary buttons are outlined, never filled.
- [ ] Animate sizes over 600ms and highlights over 400ms. Stop fan spin and memory pulse when `Platform.getPreferences().isReducedMotion()` is true.
- [ ] The top bar has the logo, "Builder", search and cart. On startup, open the database and call `sendWaitingEmails()` in the background. On `StorageException`, show "Rigsemble can't open its data file", the file path and a Try again button.
- [ ] Tests pass. Compare a screenshot with the prototype. Commit `feat: add app shell and 2D PC view`.

### Task 10: Builder screen

**Files:** Create `ui/BuilderScreen`, `OptionsPanel`, `SummaryPanel`, `SearchPalette`. Test: `ui/BuilderScreenTest.java`, `ui/SearchPaletteTest.java`.

**Consumes:** `AppState`, `CaseView2D`, `Compatibility`, `PerformanceEstimator`, `Advisor`, `AutoBuilder`.
**Produces:** `BuilderScreen(AppState, Navigator)`; `SearchPalette.search(Catalog, String): List<Part>` (at most 8).

- [ ] Write builder tests: choosing the 4090 changes the total to `PKR 915,500` and shows "1 compatibility issue". Auto-build at 400,000 keeps the build and shows "No compatible build fits PKR 400,000. Try PKR 410,000 or more." At 410,000 it selects the 403,500 build. "Review build" opens `FINAL_BUILD`.
- [ ] Write search tests: "rtx" finds two parts, "zzz" finds none, and laptops never appear. Choosing a part selects it, makes its category active and closes the palette.
- [ ] Run them and see them fail. Implement the three columns (280, flexible, 320) from the handoff, without "Save to dashboard". Each column scrolls by itself. Calculate the suggested amount from the cheapest compatible build, rounded up to 10,000.
- [ ] Ctrl+K opens search, the arrow keys and Enter choose, and Esc closes. Show "Ctrl K" instead of "⌘K".
- [ ] Tests pass. Check it at 1360x900 and 1280x720. Commit `feat: add builder screen`.

### Task 11: Final build in 2D and 3D

**Files:** Create `ui/FinalBuildScreen`, `ui/CaseView3D`. Test: `ui/CaseView3DTest.java`, `ui/FinalBuildScreenTest.java`.

**Produces:** `CaseView3D(Build)` with `partNode(Category): Node`, `resetView()` and `static isSupported(): boolean`; `FinalBuildScreen(AppState, Navigator, boolean supports3D)`.

- [ ] Write 3D tests: every category has a node. GPU, PSU and case widths match `CaseLayout` for all their options. `resetView` restores the starting angle and zoom.
- [ ] Write screen tests: a conflict disables "Add to cart" and shows the rule's message. A valid build adds one cart line and shows a toast. Without 3D support, the 3D button is disabled and 2D shows.
- [ ] Run them and see them fail. Implement with a `SubScene`, depth buffer and `PerspectiveCamera`. Centre X and Y on the case. Depths: case 220, motherboard 6, GPU 50, cooler 70, memory 30, SSD 4, PSU 140, front fans 25. The motherboard sits at the back panel and parts stand in front of it. Case walls are see-through and drawn last, with the front open.
- [ ] Drag rotates (tilt limited to ±60°), and scrolling zooms from 0.6x to 2x. `isSupported` checks `ConditionalFeature.SCENE3D`.
- [ ] Tests pass. Check 3D by eye with both cases and all three GPUs. Commit `feat: add final build review`.

### Task 12: Cart, checkout, payment and confirmation screens

**Files:** Create `ui/CartPanel`, `CheckoutScreen`, `PaymentScreen`, `ConfirmationScreen`. Modify `TopBar`, `RigsembleApp`. Test: `ui/PurchaseFlowTest.java`.

**Consumes:** `Cart`, `CheckoutValidator`, `OrderService`, `MockPaymentGateway`, `AppState.runAsync`.

- [ ] Write tests:
  - `emptyCartCannotCheckOut`
  - `errorsShowBesideFields`, with typed values kept.
  - `pickupHidesAddress`
  - `declineThenApprove`: the cart stays after the decline and empties after approval, with one order and one email.
  - `doubleClickPaysOnce`: buttons are disabled while processing.
  - `failedEmailOffersResend`, and Resend changes the message to "Confirmation sent to {email}".
- [ ] Run them and see them fail. Implement the 400px slide-in cart with quantity and Remove, then the three screens from the spec.
- [ ] Payment messages: "Payment was declined. No money was taken. You can try again." and "Couldn't reach the payment service. Your order is saved, so you can try again."
- [ ] Email messages: "Sending confirmation…", "Confirmation sent to {email}", "Email isn't set up, so the confirmation was saved to {path}" and "The email couldn't be sent. Your order is safe."
- [ ] After approval, clear the cart and current order ID. "Build another PC" returns to the builder with the starter build.
- [ ] Storage errors show a message on the current screen and keep what was typed.
- [ ] Tests pass. Commit `feat: add checkout, payment and confirmation`.

### Task 13: Runnable app and final check

**Files:** Create `package.ps1`, `README.md`, `email.properties.example`.

- [ ] `package.ps1` runs the tests, then uses `jpackage --type app-image` to create `target/dist/Rigsemble/Rigsemble.exe` with Java included.
- [ ] The README covers running, packaging, where data is stored, email setup, and how to add a real gateway. It repeats the spec's warning about needing a server before real customers use the app.
- [ ] Open the packaged `.exe` and go through items 1 to 9 of the spec's "Done when" list, recording the result of each. Item 10 is `./mvnw test`.
- [ ] Search the app for "PC Architect" and check that no password or `email.properties` is in the package.
- [ ] Commit `docs: add setup guide and packaging`.
