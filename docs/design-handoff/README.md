# Handoff: PC Architect — Visual PC Builder (options 3a desktop + 3b mobile)

## Overview
PC Architect is a PC builder and hardware store. This handoff covers the **Smart / Visual PC Builder** screen. Its main control is an interactive virtual PC case: clicking a part inside the case (or in the left rail) opens that category's options, and choosing an option updates the render, totals, compatibility checks, performance estimates and upgrade advice straight away. Currency is **PKR**. All prices are **fictional samples**. Checkout is **simulated** and processes no payment.

Target stack (from the brief): **Next.js (App Router) + React + TypeScript + Tailwind CSS + shadcn/ui + Motion + Recharts**. Icons: the design uses **Phosphor** (the design-system choice). Lucide is acceptable if the team standardises on it; the icon mapping is below. The backend will come later as a **Java OOP service**. Keep data access behind a typed API layer (see State Management).

## About the Design Files
The files in this bundle are **design references created in HTML**. They are prototypes that show the intended look and behaviour, not production code to copy. The task is to **recreate these designs in Next.js + shadcn/ui + Tailwind**, using that stack's normal patterns.

- `PC Architect Directions.dc.html`: open it in a browser (keep `support.js` beside it). It contains every explored direction. **Implement only section 3** (`#3a` desktop, `#3b` mobile), plus the shared overlays (Command palette, Cart Sheet, Toast, Checkout Dialog) used by 3a/3b. Turns 1–2 are discarded explorations.
- The `<script data-dc-script>` logic class in that file holds the working reference logic: sample data, compatibility rules, scoring formulas, auto-build search. Port it to TypeScript.
- `nocturne-styles.css`: the design-system token sheet. Port the variables into `globals.css` / the Tailwind theme.

## Fidelity
**High-fidelity.** Final colours, type, spacing, radii, glows and interactions. Recreate it pixel-accurately with shadcn primitives restyled to the tokens below. Product photos are striped placeholders until real assets arrive.

---

## Screens / Views

### 3a — Desktop builder (design width 1360px)
**Layout:** full-height page on the AMOLED ground. Top nav bar, then a 3-column CSS grid: `280px | 1fr | 320px`, min-height 820px.

**Top nav** (padding 14px 24px; bottom hairline = horizontal gradient fading over 48px each end, accent at 30% alpha)
- Logo mark: 26×26, radius 7px, 1.5px accent border, accent glow `0 0 16px accent/45%`, cube icon 15px. Wordmark "PC Architect", 16px/500.
- Links: Builder (active, text colour), Marketplace, Compare, Dashboard. 13px, neutral-400, gap 20px.
- Search trigger (opens Command palette): 260px wide, bg neutral-900, radius 8px, 13px neutral-500, magnifier icon, "Search parts", right-aligned "⌘K".
- Cart button: shadcn `Button variant="outline"` restyled as Nocturne primary (1px accent border, accent text, transparent fill). Label "Cart · {n}". Opens the Cart Sheet.

**Left column: configuration rail** (padding 20px 14px, gap 14px)
1. Purpose ToggleGroup: 2×2 grid, gap 6px. Items Gaming (game-controller), Programming (code), Editing (film-strip), AI / ML (brain). 12px, padding 8px 10px, radius 8px. Inactive: 1px neutral-800 inset ring, neutral-400 text. Active: accent ring + accent text.
2. Budget: label row (12px, "Budget" neutral-500 / value tabular-nums), shadcn `Slider` min 150,000, max 1,200,000, step 10,000, default 650,000, accent coloured. Below it, a ghost button "✦ Auto-architect" (12px, accent).
3. Component rail: 7 rows, gap 3px. Each row is a grid `26px | 1fr`, padding 9px 10px, radius 8px. Icon 19px in accent, or amber if the part has a conflict. Top line 11px neutral-500: category label left, price right. Second line 13px, part name with ellipsis. Active row: bg accent-900 plus a 2px left inset bar in accent. Hover: bg neutral-900.

**Centre column: visualizer + options** (padding 20px, gap 16px; background radial glow `ellipse 60% 45% at 50% 36%`, accent 13% → transparent 70%)
- Header: kicker "VISUAL BUILDER · CLICK A PART" (11px, 0.1em tracking, uppercase, accent) over the build name (24px/500, −0.015em). Right side: Badges for the case name (neutral) and "{fps} fps est." (accent).
- **Visualizer stage**: 480px tall, case centred.
  - Case box: **600×460** (Lian Li O11 Vision) or **500×430** (NZXT H5 Flow). Radius 14px, 1px neutral-700 border, inset 6px darker frame, outer glow `0 0 70px accent/16%`. The glass case adds a diagonal reflection streak. Width/height transition 600ms `cubic-bezier(.2,.8,.2,1)`.
  - Parts are absolutely positioned buttons in % of the case:
    - Motherboard: left 5%, top 6%, 62%×62%, dashed border, board name bottom-left 10px.
    - CPU cooler: left 20%, top 13%, 82×82 circle; inner 52px conic-gradient fan spinning 2.4s linear infinite; CPU name below it, 10px accent-200.
    - RAM: left 44%, top 10%, 4 slots 8×104px with gap 5. Two filled (accent, pulsing opacity .55→1 over 2.4s, second one delayed .3s) and two empty (dashed neutral-700), so the 2 free slots are visible. Capacity label above.
    - SSD (M.2): left 12%, top 44%, 84×14.
    - GPU: left 7%, top 51%. Size depends on model: RTX 4070 Super **300×40**, RX 7800 XT **322×46**, RTX 4090 **372×60**. Accent gradient fill, glow, name left (11px), two spinning fans on the right (1.4s). Size transitions over 600ms. *(Recommended improvement: show three fans when the RTX 4090 is selected; the logic exposes `gpuFans`.)*
    - Front intake: right 4%, top 6%, 22%×62%, 3 fans spinning at 3s (decorative, not clickable).
    - PSU: left 5%, bottom 5%, width **150px** (750W) or **190px** (1000W), height 18%. Shows "{W}W PSU" and "{draw}W draw".
    - Case chip: bottom-right, "Case" with tower icon.
  - Slot states, shared by every clickable part:
    - default: border neutral-700, no fill.
    - **active category**: border accent, fill accent 16%, glow `0 0 28px accent/45%`.
    - **conflict**: border amber `oklch(0.75 0.14 35)`, glow amber 45%.
    - Transition all 400ms.
- **Options panel** (radius 14px, 1px neutral-900 inset ring, darker bg, padding 16px): title "{Category} · {current part}" (15px/500, part name 13px neutral-500), right side "Fictional sample prices". A 3-column grid of option cards built as a shadcn `RadioGroup`:
  - Card: padding 12px, radius 8px, inset ring neutral-800. Selected: ring accent plus glow `0 0 22px accent/22%`.
  - Row 1: radio dot (16px ring, 8px inner fill when selected) and a status Badge (pill, 11px). Badge text: "Fits AM5" / "Socket clash" (amber, amber 14% bg) / "{W}W" for GPUs / "Compatible".
  - Name 14px, spec 12px neutral-500.
  - Price row: price, and on the right the delta versus the current part ("Selected" in accent-300, "+ PKR x" in neutral-400, "− PKR x" in green `oklch(0.8 0.12 160)`).

**Right column: summary** (padding 20px 18px, gap 16px, slightly darker bg)
1. Total: kicker "BUILD TOTAL · SAMPLE PRICES", amount 34px/500 tabular. Then a 3px budget progress bar (accent, or amber when over budget) and the note "PKR x under budget" / "PKR x over budget".
2. Compatibility `Alert`: 1px border (neutral-800 when clear, amber 50% when there are issues). Title has a shield-check (green) or warning (amber) icon and reads "All parts compatible" / "N compatibility issue(s)". Below it, 4 check lines (12px, neutral-400) with ✓ or ⚠.
3. Performance: 4 `Progress` bars (4px, accent with glow, width transition 500ms). Labels "{Grade} · {score}". Grades: ≥90 Elite, ≥75 Excellent, ≥60 Strong, else Capable.
4. Future-ready advisor: kicker with compass icon, then an `Accordion` (single, collapsible) of 3 items. Item rows have fading hairline separators.
5. Actions, pinned to the bottom: primary "+ Add complete build to cart" (padding 11px, accent glow), which adds the build to the cart and shows a toast. Secondary "Save to dashboard", which shows a toast.

### 3b — Mobile builder (390px wide)
- Header: menu icon, build name (500), cart icon button 44×44 (opens the Sheet).
- Visualizer card: 300px tall, radius 14px, radial accent glow. A simplified version of the 3a case with the same click-to-select parts and slot states (CPU 54px, RAM 4 slots of 6×70, GPU 72% wide with height by model, PSU, case button 44×44, front fans).
- Section row: category name (16px/500) left, compatibility summary right (coloured green or amber).
- Option list: vertical radio cards (min-height 44px; radio, name/spec, price/delta).
- Sticky bottom bar: radius 14px, 1px accent border plus glow. Shows "{fps} fps est. · 1440p" and the total, with an "Add build" button (min-height 44px).
- Every touch target is ≥44px.

### Shared overlays
- **Command palette** (shadcn `CommandDialog`): 560px wide, top 14%, radius 14px. Input "Search CPUs, GPUs, monitors…" and an "esc" kbd. Results show icon / name / "{group} · {spec}" / price, plus "In build" when the part is already selected. Picking a part swaps it into the build, focuses its category and shows a toast. Picking a marketplace product adds it to the cart. Empty state: "No results found." Footer hints: "↵ select", "↑↓ navigate". Bind ⌘K / Ctrl+K.
- **Cart** (shadcn `Sheet`, right side, 400px): title "Cart" plus the subtitle "Builds and marketplace items · sample prices", line items with a 44px thumbnail, empty state, and a "Checkout · simulated" button that opens the Checkout dialog.
- **Toast** (Sonner, bottom-right): check icon, message, "View cart" action.
- **Checkout** (`Dialog`): cart lines, delivery RadioGroup (Standard, 3–5 days nationwide, Free · Express, next day LHE/KHI/ISB, PKR 1,500 · Store pickup, Hafeez Centre Lahore, Free), total, and the disclaimer "No payment is processed. Prices are fictional samples." "Place simulated order" switches to a success state, "Order PCA-24817 placed", and empties the cart.

---

## Interactions & Behavior
- Clicking a case part or a rail row sets `activeCategory`. Slot highlight, rail highlight and the options panel all follow it.
- Choosing an option sets `selection[category]`, which recomputes the total, budget bar, compatibility, performance, fps, advisor and case/GPU/PSU geometry. Animate size changes with Motion `layout` or CSS transitions (600ms `cubic-bezier(.2,.8,.2,1)`).
- Purpose ToggleGroup changes the scoring emphasis, the build name prefix (Gaming→Vanguard, Programming→Forge, Editing→Prism, AI/ML→Synapse) and the auto-build objective.
- **Auto-architect**: an exhaustive search over all option combinations (288 in the sample data). It filters out combinations that are over budget or have compatibility issues, then maximises the purpose score and breaks ties by lower price. Move this to the backend later.
- Fans: continuous rotation (`@keyframes spin`). Respect `prefers-reduced-motion` by stopping both the spin and the pulse.
- Hover: rail rows and option cards go to bg neutral-900. Buttons follow the Nocturne states (outline primary: hover accent 12% tint, active 22%).
- Focus: `:focus-visible { outline: 2px solid var(--color-accent); outline-offset: 2px }`. Every case part is a real `<button>` with an `aria-label` such as "Graphics: GeForce RTX 4070 Super — change".
- Responsive: ≥1280 uses 3 columns. 1024–1279 stacks the summary under the visualizer. <768 uses the 3b layout.

## Compatibility & estimation rules (reference — port exactly, later served by the Java backend)
- **Socket**: `cpu.socket !== motherboard.socket` produces the conflict "Socket mismatch: {cpu} is {sock}, board is {sock}" and flags cpu and motherboard.
- **Power**: `draw = cpu.tdp + gpu.tdp + 110`. Required = `ceil(draw × 1.35 / 50) × 50`. If `psu.watts < required`, the conflict is "PSU under-spec: {draw}W draw needs ≥{required}W with transient headroom" and flags the PSU.
- DDR5 support and GPU clearance always pass with the sample data. Keep these as rule objects so more can be added.
- Scores (0–100), where g = gpu.score, c = cpu.score, r = ram.score:
  - Gaming = 0.72g + 0.28c
  - Programming = 0.6c + 0.4r
  - Editing = 0.4g + 0.4c + 0.2r
  - AI/ML = 0.78g + 0.22r
- FPS (1440p ultra est.) = `round(1.55g + 0.25c)`.
- Advisor (3 items): memory headroom (32GB: "2 free DIMM slots…", 64GB: "Memory maxed for now…"), socket longevity (AM5 vs LGA1700 text), PSU readiness (≥1000W vs less).
- Currency format: `"PKR " + n.toLocaleString("en-US")`. The rail uses the full format. Mobile uses the short form "112K".

## Sample data (fictional prices, PKR)
| Category | Options (name · spec · price · extra) |
|---|---|
| CPU | Ryzen 7 7800X3D · 8C/16T AM5 120W · 112,000 · score 92 · Ryzen 5 7600 · 6C/12T AM5 65W · 58,500 · 68 · Core i7-14700K · 20C/28T LGA1700 253W · 118,000 · 90 |
| GPU | RTX 4070 Super 12GB · 220W · 189,000 · 72 · RX 7800 XT 16GB · 263W · 162,000 · 69 · RTX 4090 24GB · 450W · 585,000 · 100 |
| Motherboard | MSI MAG B650 Tomahawk · AM5 · 72,000 · ASUS Prime Z790-P · LGA1700 · 68,000 |
| Memory | 32GB DDR5-6000 CL30 · 34,500 · score 72 · 64GB DDR5-6000 CL30 · 66,000 · score 96 |
| Storage | Samsung 990 Pro 2TB · 41,000 · WD Black SN770 1TB · 21,500 |
| PSU | Corsair RM750e 750W · 29,000 · Corsair RM1000x 1000W · 46,000 |
| Case | Lian Li O11 Vision · 42,000 · NZXT H5 Flow · 26,000 |

## State Management
Suggested: Zustand (or React context) for the client, with server data from a typed API client.
```ts
type Category = 'cpu'|'gpu'|'mb'|'ram'|'ssd'|'psu'|'cas';
type Purpose = 'Gaming'|'Programming'|'Editing'|'AI / ML';
interface Part { id: string; category: Category; name: string; shortName?: string; spec: string; pricePkr: number;
  socket?: 'AM5'|'LGA1700'; tdpW?: number; watts?: number; score?: number; capacityGb?: number; }
interface BuilderState { purpose: Purpose; budgetPkr: number; selection: Record<Category, string /* partId */>;
  activeCategory: Category; cart: CartLine[]; cmdOpen: boolean; sheetOpen: boolean; checkout: { open: boolean; delivery: 'standard'|'express'|'pickup'; placed: boolean } }
interface CompatibilityIssue { rule: 'SOCKET'|'POWER'|string; parts: Category[]; message: string }
```
Derived values (compute with selectors / `useMemo`): `total`, `issues`, `scores`, `fps`, `drawW`, `advisor`, `visualGeometry`.

**Java backend readiness:** shape the API to map onto OOP entities. `Part` is an abstract class with subclasses `Cpu`, `Gpu`, `Motherboard`, `Memory`, `Storage`, `PowerSupply`, `Case`. Add `Build`, a `CompatibilityRule` interface (`SocketRule`, `PowerRule`, …), a `PerformanceEstimator` strategy for each purpose, plus `Cart`, `Order` and `OrderStatus`. Suggested endpoints: `GET /parts?category=`, `POST /builds/validate`, `POST /builds/estimate`, `POST /builds/auto`, `POST /orders` (simulated). Keep the rule and estimator logic client-side behind the same interface until the backend exists.

## Design Tokens (Nocturne)
- Ground `--color-bg` #161826. The AMOLED ground in 3a/3b is `color-mix(in oklch, #161826 30%, black)`. Side panels use 55%.
- Surface #232532 · Text #e9e9ed · Divider = text 16% alpha.
- Accent #9184d9. Ramp: 100 #f5f4ff, 200 #e7e5fe, 300 #d2cefd, 400 #b5abfc, 500 #968ae0, 600 #796cbf, 700 #5d5294, 800 #423a6a, 900 #2b2741.
- Neutral ramp: 100 #f3f5fe, 200 #e4e7f5, 300 #cfd3e5, 400 #b2b6ca, 500 #9397ab, 600 #75798c, 700 #595d6c, 800 #3f424d, 900 #292b31.
- Status (harmonised OKLCH): warning/conflict `oklch(0.75 0.14 35)`, success `oklch(0.8 0.12 160)`.
- Type: Inter. Headings weight 500 (never bolder), body 400. Sizes used: 10, 11, 12, 13, 14, 15, 16, 17, 24, 34. Kickers are 11px, uppercase, 0.1em tracking. Numbers use `tabular-nums`.
- Spacing (0.7× density): 2.8, 5.6, 8.4, 11.2, 16.8, 22.4px. The layout also uses gaps of 3, 6, 10, 14, 16 and 20px.
- Radius: sm 4, md 8, lg 14. Pills 999.
- Shadows: sm `0 0 0 1px #3f424d`, md `0 0 0 1px #595d6c, 0 6px 18px rgba(0,0,0,.55)`, lg `0 0 0 1px #9397ab, 0 16px 40px rgba(0,0,0,.65)`.
- Glows (accent as light): `0 0 16–28px color-mix(accent 25–45%, transparent)`.
- Rules: freestanding hairlines fade to transparent over 48px at each end.
- Buttons: primary is an **outline** (1px accent border, accent text, no fill), never a solid fill.

shadcn mapping: set `--primary` to the accent and `--background` / `--card` / `--muted` / `--border` / `--ring` from the tokens above. Override the default `Button` so variant `default` renders the outline style.

## Assets
- Icons (Phosphor → Lucide): cube→Box, cpu→Cpu, graphics-card→Gpu (or MonitorCog), circuitry→CircuitBoard, memory→MemoryStick, hard-drives→HardDrive, lightning→Zap, desktop-tower→PcCase, game-controller→Gamepad2, code→Code, film-strip→Film, brain→Brain, sparkle→Sparkles, compass→Compass, shield-check→ShieldCheck, warning→TriangleAlert, shopping-cart-simple→ShoppingCart, magnifying-glass→Search, bookmark-simple→Bookmark.
- Product imagery: placeholders only. Use photos shot on dark backgrounds, shown with `mix-blend-mode: lighten`.
- The visualizer is built from CSS shapes (no image assets). A later 3D or exploded view could use three.js.

## Files
- `PC Architect Directions.dc.html`: the prototype. Sections `#3a` and `#3b` are the reference; the logic class holds the data, rules and handlers.
- `support.js`: the runtime needed to open the prototype in a browser.
- `nocturne-styles.css`: the design-system tokens and component classes.
