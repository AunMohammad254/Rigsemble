<div align="center">

<img src="src/main/resources/icon-256.png" width="96" alt="Rigsemble logo">

# Rigsemble

**Build a PC, check that every part fits, see it in 3D and order it, in one desktop app.**

[![Release](https://img.shields.io/github/v/release/AunMohammad254/Rigsemble?color=9184d9)](https://github.com/AunMohammad254/Rigsemble/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-2c2850)](LICENSE)
![Platform](https://img.shields.io/badge/platform-Windows%2064--bit-2c2850)
![Java](https://img.shields.io/badge/Java-25-2c2850)
![JavaFX](https://img.shields.io/badge/JavaFX-25-2c2850)

[**Download**](https://github.com/AunMohammad254/Rigsemble/releases/latest) · [Features](#features) · [Build from source](#build-from-source) · [OOP guide](docs/OOP-GUIDE.md) · [Presentation](Rigsemble-Presentation.pdf)

<img src="docs/images/builder.png" width="850" alt="The builder, with a finished PC, its price, its compatibility checks and its scores">

</div>

Rigsemble is a Windows desktop program for a PC shop, written in Java and JavaFX as an object-oriented programming project. Customers build a PC from parts and buy it. The owner signs in to the same program to handle orders, prices and stock.

> [!NOTE]
> This is a demonstration. **No money is ever taken**, because payment is a test, and the prices are made-up numbers in Pakistani rupees (PKR).

## Download and try it

You need 64-bit Windows. Nothing else has to be installed, because Java is included.

1. Download **`Rigsemble.zip`** from the [latest release](https://github.com/AunMohammad254/Rigsemble/releases/latest).
2. Right-click the zip and choose **Extract All**. The app doesn't start from inside the zip.
3. Open the extracted `Rigsemble` folder and double-click **`Rigsemble.exe`**.

Windows may show "Windows protected your PC", because the app is not code-signed. Choose **More info**, then **Run anyway**.

**A quick tour**

1. Choose a processor and a motherboard, and watch them appear in the case.
2. Choose an Intel processor for an AMD motherboard to see a compatibility warning.
3. Set a budget and choose **Auto-build**.
4. Choose **Review build**, then **3D**, and drag to turn the PC.
5. Add it to the cart and check out. Made-up details are fine.
6. Choose **Owner**, set a password, and mark the order as packed.
7. Follow the order under **Find my order**.

To remove Rigsemble, delete its folder. Its data is in `%APPDATA%\Rigsemble`, which you can delete too.

## Features

| For customers | For the shop owner |
| --- | --- |
| Build a PC from eight kinds of parts | Sign in with a password |
| Seven compatibility checks while you build | Search and filter orders |
| Auto-build for a purpose and a budget | Move orders from paid to delivered, or cancel them |
| 2D and 3D views of the PC | Change prices and stock |
| Performance scores, an fps estimate and upgrade advice | Add new parts, or hide them from customers |
| Cart, checkout, test payment and order tracking | Stock goes down and up with orders |

<table>
  <tr>
    <td width="50%"><img src="docs/images/view-3d.png" alt="The finished PC in 3D"><br><b>3D view.</b> Turn and zoom the finished PC.</td>
    <td width="50%"><img src="docs/images/compatibility.png" alt="A socket mismatch between a processor and a motherboard"><br><b>Compatibility.</b> Problems are explained at once.</td>
  </tr>
  <tr>
    <td colspan="2" align="center"><img src="docs/images/owner-orders.png" width="70%" alt="The owner's order list"><br><b>Owner's side.</b> Orders, parts, prices and stock.</td>
  </tr>
</table>

## How it is made

| Area | Technology |
| --- | --- |
| Language and interface | Java 25, JavaFX 25 |
| Database | SQLite |
| Email | Angus Mail (SMTP) |
| Tests | JUnit, GreenMail |
| Build and packaging | Maven, jlink, jpackage |

The code is in `src/main/java/com/rigsemble`:

| Package | What it does |
| --- | --- |
| `catalog` | The kinds of parts, and their stock |
| `build` | Compatibility rules, Auto-build, scores and advice |
| `order`, `checkout`, `payment` | The cart, orders, delivery and payment |
| `notify` | Confirmation emails |
| `owner` | The owner's account and session |
| `storage` | The database |
| `ui` | The screens, and the 2D and 3D views |

**For the course:** [docs/OOP-GUIDE.md](docs/OOP-GUIDE.md) shows where encapsulation, abstraction, inheritance and polymorphism are in the code, with a class diagram and likely questions. [docs/PART-SOURCES.md](docs/PART-SOURCES.md) lists where the part measurements come from.

## Contents

- [Build from source](#build-from-source)
- [Where Rigsemble keeps its files](#where-rigsemble-keeps-its-files)
- [Email](#email)
- [The owner's side](#the-owners-side)
- [Adding a real payment gateway](#adding-a-real-payment-gateway)
- [Known limits](#known-limits)
- [Licences](#licences)

## Build from source

You need a JDK (Java Development Kit), version 25 or newer, and an internet connection the first time, so Maven can download the libraries. To install a JDK, download Temurin 25 from <https://adoptium.net> (Windows, x64, the `.msi` installer) and run it. Maven does not need to be installed: the project brings its own (`mvnw.cmd`).

```powershell
git clone https://github.com/AunMohammad254/Rigsemble.git
cd Rigsemble
```

### Run it

```powershell
.\mvnw.cmd javafx:run
```

The first run downloads libraries and takes a few minutes. A window called Rigsemble opens.

### Run the tests

```powershell
.\mvnw.cmd test
```

This runs the automated tests (over 500): the compatibility rules, the price and power formulas, totals, order states, payment results, email (including encrypted sending to a local test server), the database, the owner's side, the OOP guide, and the whole customer journey through the real screens. They use temporary folders and never touch `%APPDATA%\Rigsemble`. Some tests open short-lived windows. A few lines that start with WARNING come from tests that cause problems on purpose. The end says BUILD SUCCESS when everything passes.

### Create Rigsemble.exe

```powershell
powershell -ExecutionPolicy Bypass -File .\package.ps1
```

The script:

1. finds your JDK (from `JAVA_HOME`, or the usual install places, and tells you if there is none),
2. runs all the tests and stops if any fails,
3. builds the program and creates the folder `target\dist\Rigsemble`, and puts a copy of this `README.md` and of `email.properties.example` in it.

This takes a few minutes. When it ends it prints the folder and its size (about 73 MB). It works from any folder, also one with spaces in its name, and it only deletes its own output under `target`.

**Copy the whole `Rigsemble` folder, not only `Rigsemble.exe`.** The `.exe` is a small starter. The program itself (`app`) and its copy of Java (`runtime`) sit next to it, and it does not start without them. You can put the folder anywhere you like, for example on the Desktop or a USB stick, also in a folder whose name has spaces. To start the program, double-click `Rigsemble.exe`. To make a shortcut, right-click the `.exe`, choose Show more options, then Send to, then Desktop.

Good to know:

* The `.exe` is not code-signed, so Windows may show "Windows protected your PC" the first time. Choose More info, then Run anyway. Signing needs a certificate that you buy from a certificate authority.
* No console (black) window opens.
* JavaFX may write "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" to its error output. It is a harmless warning: Rigsemble starts from the class path on purpose (through `com.rigsemble.Launcher`), and the warning is only visible if you start Java from a console. It never appears on screen.
* The first start on a computer unpacks small helper files: for JavaFX into `%USERPROFILE%\.openjfx` and for the database into the temporary folder. This is normal.
* The icon, `packaging\rigsemble.ico`, is drawn from the app's own cube logo by `packaging\MakeIcon.java`. The comment at the top of that file says how to run it again if the logo changes.
* If the program ever fails to start on some computer, run `package.ps1 -FullRuntime`. It builds the bigger package with every Java module included.

## Where Rigsemble keeps its files

Everything is in one folder: `%APPDATA%\Rigsemble`, usually `C:\Users\<you>\AppData\Roaming\Rigsemble`. Paste `%APPDATA%\Rigsemble` into the File Explorer address bar to open it.

| File | What it is |
| --- | --- |
| `rigsemble.db` | The database: the parts with their prices and stock, the owner's password as a hash that can't be turned back into the password, and every order, with the customers' names, phone numbers and addresses. Back this file up, and keep it and your backups private. |
| `outbox\RS-000001.eml` | A confirmation email that was saved instead of sent (see below). Double-click an `.eml` file to read it in your mail program. The number is the order number. |
| `email.properties` | Your email settings. You create it. |
| `rigsemble-v1-backup.db` | Only there if you used version 1: a copy of its database, made just before the update. It holds customers' details too. |
| `rigsemble.lock` | Always empty. It stops a second copy of Rigsemble from using the same database. |

Only one copy of Rigsemble can use the folder at a time. A second copy says "Rigsemble is already open".

## Email

Rigsemble sends the customer a confirmation email when an order is paid.

* **Without setup**, nothing is sent. The email is saved in the `outbox` folder, and the confirmation screen says where. This is fine for testing.
* **With setup**, it is sent through your email account.

### Set up email, step by step

1. Decide which email account will send the emails, for example an address made for the shop.
2. Find your provider's **SMTP server name** and **port**. Search for "<your provider> SMTP settings". For example Gmail uses `smtp.gmail.com` with port 587, and security `starttls`.
3. Create an **app password** for that account. Most providers do not accept your normal password from other programs. An app password is a separate password for one program that you can delete at any time. You usually make it in the account's security settings, and 2-step verification must be switched on first. Some providers no longer allow password sign-in at all. Then this program cannot send through them, and you will need a different provider or a small server (see "Known limits").
4. Open `%APPDATA%\Rigsemble` in File Explorer. If the folder does not exist yet, start Rigsemble once.
5. Copy `email.properties.example` into it and rename the copy to `email.properties`. You find `email.properties.example` in the `Rigsemble` folder next to `Rigsemble.exe` (`package.ps1` puts it there), or in the project folder. (In File Explorer, turn on View, then Show, then File name extensions, so you are not creating `email.properties.txt` by mistake.)
6. Open `email.properties` with Notepad and replace each value. Every setting has a comment that explains it.
7. Close Rigsemble if it is open, and start it again. The file is read at start.
8. Place a test order with your own email address, and check that the email arrives. Look in the spam folder too.

If a setting is missing or badly written, Rigsemble still starts. The confirmation screen says which setting needs fixing (it names it, never shows its value) and saves the email in the outbox instead.

If the password or the server is wrong, the confirmation screen shows "The email couldn't be sent". Check the host, port, security and app password in `email.properties`, then close Rigsemble and start it again. Emails that could not be sent are tried again at each start. If you run Rigsemble from the source code, the reason is also printed in the PowerShell window (it never contains the password or the customer's details).

If sending fails (for example the internet is down), the order stays paid and the confirmation screen shows a **Resend email** button. A paid order whose email was never attempted (for example the program was closed first), or whose email failed, is tried again the next time Rigsemble starts.

**Never commit `email.properties`.** The `.gitignore` file already excludes it, and the packaging does not copy it into the `Rigsemble` folder. It holds a password.

## The owner's side

Choose **Owner** in the top bar. The first time, you choose a password of at least 8 characters. There is no default password, so do this before customers use the computer.

You are signed out when you choose Sign out, when the program closes, and after 10 minutes without using the owner's screens. After 5 wrong passwords, sign-in waits 30 seconds.

### Orders

The list shows paid orders, newest first. Use the buttons above it for one status, including unpaid orders, or search by order number, name or phone. Choose an order to see everything about it and move it to its next step: Packed, Sent, then Delivered. Store pickup says Ready to collect and Collected instead.

An order can be cancelled until it is sent. Its parts go back in stock. An order from version 1 doesn't say exactly which parts it used, so correct the stock by hand after cancelling one. The program tells you when.

Customers can follow their order under **Find my order**, with the order number and the phone number they used.

### Parts, prices and stock

Under **Parts** you can change a price or the stock, hide a part from customers, and add a new part. The form asks only for what that kind of part needs.

* Type prices as whole numbers like `235000`, without commas.
* A part with 0 in stock shows "Out of stock" and can't be chosen. Stock goes down when an order is paid.
* A new price is used at once, but PCs already in a cart and old orders keep theirs.
* Parts are never deleted, only hidden. At least one part of each kind has to stay visible.
* The measurements decide whether parts fit together, so take them from the maker's website. [docs/PART-SOURCES.md](docs/PART-SOURCES.md) lists where the sample parts' measurements come from.
* The speed numbers from 1 to 100 are rough. Compare a new part with one that is already there.

### If you forget the password

It can't be recovered, because only its hash is stored. It can be reset by someone who can open the computer's files:

1. Close Rigsemble and make a copy of `rigsemble.db`.
2. Open `rigsemble.db` with a free program such as DB Browser for SQLite (<https://sqlitebrowser.org>).
3. Delete the only row of the `owner` table and save. Don't change anything else.
4. Start Rigsemble and choose **Owner**. It asks for a new password.

### Updating from version 1

Start version 2 and it updates the database by itself. It first saves a copy as `rigsemble-v1-backup.db` in the same folder. Orders, and prices you changed, are kept. Each part starts with 10 in stock, so correct that under Parts.

Other values you changed in the database are kept too. A graphics card, motherboard, memory kit or case that you added by hand, or turned into another one by changing its name, has no measurements. It is hidden, and is at the top of the parts list as "Needs measurements". Fill them in, then show it to customers.

Version 1 can't open the updated database. To go back, close Rigsemble and put the copy back as `rigsemble.db`. Orders made after the update are then missing.

## Adding a real payment gateway

Rigsemble talks to payments through one small interface, `com.rigsemble.payment.PaymentGateway`:

```java
PaymentResult pay(String orderNumber, long amountPkr);   // APPROVED, DECLINED or UNAVAILABLE
```

`MockPaymentGateway` is the test version. To use a real gateway (a payment company's service) a programmer writes a second class that implements `PaymentGateway`, and uses it in `RigsembleApp.start` instead of the mock. A few places still name `MockPaymentGateway` (`AppStartup`, `AppServices`), and the payment screen's test choices and "Test payment" labels belong to the mock (`PaymentScreen`, `TestPaymentChoices`), so those need changing too. The email text (`OrderEmail`) also says "Test payment". This is a small job for a programmer, but not a one-line change.

The rules for an implementation, written in `PaymentGateway.java`, are:

* **It blocks** until the gateway answers. It is called from a background thread, never from the screen thread.
* **The order number together with the amount is an idempotency key** (a "do this only once" key). If the same order number comes again with the same amount and was already charged, return `APPROVED` and do not charge again. If it comes again for a different amount, do not charge, never return `APPROVED`, and throw an unchecked exception (the app treats that as "no answer"). Never invent a new key for each attempt: that allows a double charge. Most gateways accept such a key in their request, so pass the order number and keep the amount fixed.
* **`DECLINED`** only when the gateway clearly refused the payment and nothing was charged.
* **`UNAVAILABLE`**, or an exception, when there is no answer (timeout, network error, unclear response).

### Before real customers use it

* **Secret keys must not be in the desktop app.** A payment gateway gives you a secret key. Anything inside an installed program can be taken out of it, and whoever has the key can charge or refund money. The same is true for a shared email password. So before real customers use Rigsemble, you need a **small server** that you run: the app asks the server to take the payment and send the email, and only the server holds the keys. The server sits behind the same two interfaces (`PaymentGateway` and `EmailSender`). The mock and an email account on the owner's own computer are fine until then.
* **"No answer" does not mean "not charged".** With a real gateway, a timeout can happen after the customer was charged. Today the app treats `UNAVAILABLE` as "not charged" and lets the customer edit the order and pay again. With real money that can charge twice, or leave a paid order that the app thinks is unpaid. A real gateway therefore needs a saved **"payment unknown"** state for orders. While an order is in that state, it must not be edited or submitted again. The app has to ask the gateway for the real answer first, using a status check with the order number. That check must also run **at startup**, in case the app crashed while a payment was in progress. Without it, the app can lose track of money.

## Known limits

* **Test payment only.** A real gateway needs a server, as explained above.
* **Email password on the same computer.** Fine for the owner's own machine, not for a program given to customers.
* **One computer, one database.** Orders and stock live in one file on one computer. Customers use the program on that computer, not from home.
* **The password protects the screens, not the files.** Customer details are not encrypted. Anyone who can open the computer's files can read the database.
* **The speed and fps numbers are rough estimates**, not measurements.
* **Sample catalog and PKR only.** Prices are whole rupees, and the catalog is a small sample.
* **Windows only.** The package is for 64-bit Windows. The code is plain Java and JavaFX, so a programmer can build for other systems, but that was not tested.
* **Not signed.** Windows shows a warning for unsigned programs (see above).
* **3D view** needs a graphics card driver that supports it. If it does not, the 3D button is switched off and the 2D picture is used.
* **Window size.** The window opens at 1360 x 900 and cannot be smaller than 1280 x 720. On a screen whose usable area (without the taskbar) is too small for that, the window opens as large as the area allows, centred, and the smallest size shrinks to the area.
* **English only.**

## Licences

Rigsemble bundles these. The licences below come from the files and project descriptions (POMs) of the exact versions in this project.

| Part | Version | Licence | Where it is stated |
| --- | --- | --- | --- |
| Inter (font) | the two files in `src/main/resources/fonts` | SIL Open Font License 1.1, copyright The Inter Project Authors | `src/main/resources/licenses/Inter-LICENSE.txt` |
| Phosphor Icons | the icons in `src/main/resources/icons` | MIT, copyright 2023 Phosphor Icons | `src/main/resources/licenses/Phosphor-LICENSE.txt` |
| JavaFX (OpenJFX) | 25.0.5.1 | GNU GPL version 2 with the Classpath Exception | the JavaFX POM (`GPLv2+CE`) |
| SQLite JDBC (org.xerial) | 3.54.1.0 | Apache License 2.0 | its POM, and `META-INF/maven/org.xerial/sqlite-jdbc/LICENSE` inside the jar (the jar also holds `LICENSE.zentus`, a BSD-style notice for the original driver code) |
| Angus Mail | 2.0.5 | Eclipse Public License 2.0, or GNU GPL version 2 with the Classpath Exception | the `SPDX-License-Identifier` line in its POM, and `META-INF/NOTICE.md` inside the jar |

Also inside the package, because the mail and database libraries need them:

| Part | Version | Licence (from its POM) |
| --- | --- | --- |
| Jakarta Mail API | 2.1.5 | EPL 2.0, GPL 2 with Classpath Exception, and EDL 1.0 |
| Jakarta Activation API | 2.1.4 | EDL 1.0 (BSD-3-Clause) |
| Angus Activation | 2.0.3 | EDL 1.0 (BSD-3-Clause) |
| SLF4J API and SLF4J NOP | 2.0.20 | MIT (`META-INF/LICENSE.txt` inside the jars) |
| Java runtime (Eclipse Temurin JDK 25, trimmed) | 25.0.5.1 | GPL version 2 with the Classpath Exception. Its notices are in `runtime\legal`. |

Test-only libraries (JUnit and GreenMail) are not part of the package.

Rigsemble's own code is released under the [MIT License](LICENSE). The parts listed above keep their own licences.
