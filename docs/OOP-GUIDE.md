# The four OOP pillars in Rigsemble

Object-oriented programming (OOP) means building a program from objects that hold their own data and know what to do with it. It rests on four ideas, called pillars. This guide shows where each one is in Rigsemble, with real code.

A test called OopGuideTest checks this guide whenever the tests run: every class, method, link and line of code here must exist in the program.

| Pillar | In one sentence | Open this file first |
| --- | --- | --- |
| Encapsulation | An object protects its own data. | [StockItem](../src/main/java/com/rigsemble/catalog/StockItem.java) |
| Abstraction | You use what something does without knowing how. | [PaymentGateway](../src/main/java/com/rigsemble/payment/PaymentGateway.java) |
| Inheritance | Classes share what they have in common through a parent. | [Part](../src/main/java/com/rigsemble/catalog/Part.java) |
| Polymorphism | The same call does the right thing for each kind of object. | [CompatibilityRule](../src/main/java/com/rigsemble/build/CompatibilityRule.java) |

## Class diagram

![Rigsemble's main classes and what they inherit from](class-diagram.svg)

If the picture doesn't show, open [diagram](class-diagram.svg) in a browser.

## 1. Encapsulation

**In plain words:** data is private, and other code can only change it through methods that check the rules. It is like a bank machine: you can ask for money, but you can't reach into the safe.

### Example: stock can never go below zero

[StockItem](../src/main/java/com/rigsemble/catalog/StockItem.java) is a part on the shop's shelf. Its quantity is private. Selling calls `StockItem.take()`, which refuses to take more than there is.

```java
// StockItem.java
private int quantity;
...
public void take(int count) {
    requirePositive(count);
    if (count > quantity) {
        throw new IllegalStateException("Not enough " + part.name() + " in stock");
    }
    quantity -= count;
}
```

### Example: an order can't skip a step

A paid order goes from Paid to Packed, Sent and Delivered. [Order](../src/main/java/com/rigsemble/order/Order.java) has no method to set any status on a paid order. It only has `Order.advanced()`, which gives the next step, and `Order.cancelled()`, which refuses once the order has been sent.

```java
// Order.java
private final OrderStatus status;
...
public Order advanced() {
    OrderStatus next = status.next()
            .orElseThrow(() -> new IllegalStateException("There is no next step after " + status.label()));
```

**Why it helps:** the rule is in one place. No screen can break it, not even by mistake.

**More examples:** [Cart](../src/main/java/com/rigsemble/order/Cart.java) refuses parts that don't fit together. [OwnerAccount](../src/main/java/com/rigsemble/owner/OwnerAccount.java) counts wrong passwords, and nothing outside can reset the count.

## 2. Abstraction

**In plain words:** the program uses a simple promise, such as "take this payment", and doesn't need to know the details behind it. It is like driving a car without knowing how the engine works.

In Java, the promise is an `interface` or an `abstract` class.

### Example: taking a payment

[PaymentGateway](../src/main/java/com/rigsemble/payment/PaymentGateway.java) has one method. [OrderService](../src/main/java/com/rigsemble/checkout/OrderService.java) calls it and only knows this promise.

```java
// PaymentGateway.java
public interface PaymentGateway {
    PaymentResult pay(String orderNumber, long amountPkr);
}
```

```java
// OrderService.java
result = gateway.pay(order.number(), order.totalPkr());
```

Today, `MockPaymentGateway` implements `PaymentGateway` as a test payment that takes no money. A real one could replace it without changing how orders work.

### Example: what every check must answer

[CompatibilityRule](../src/main/java/com/rigsemble/build/CompatibilityRule.java) is an abstract class. It says what every check needs to provide, but not how any of them works.

```java
// CompatibilityRule.java
protected abstract Set<Category> needs();
protected abstract CheckResult test(Build build);
```

**Why it helps:** each piece can be replaced or tested alone. The tests use pretend payments and emails, so nothing is ever charged or sent.

**More examples:** [EmailSender](../src/main/java/com/rigsemble/notify/EmailSender.java) hides whether an email is really sent or saved in a folder. [OwnerStore](../src/main/java/com/rigsemble/owner/OwnerStore.java) hides the database from the sign-in rules.

## 3. Inheritance

**In plain words:** a class can be a special kind of another class. It gets everything the parent has and adds its own. A graphics card is a kind of part, just as a cat is a kind of animal.

### Example: the family of parts

Every part has an id, a name and a price, so these are written once, in [Part](../src/main/java/com/rigsemble/catalog/Part.java). Processors and graphics cards also use a lot of power, so they share a second parent, [PoweredPart](../src/main/java/com/rigsemble/catalog/PoweredPart.java).

* `PoweredPart` extends `Part`
* `Cpu` extends `PoweredPart`
* `Gpu` extends `PoweredPart`
* `Cooler` extends `Part`
* `AirCooler` extends `Cooler`
* `LiquidCooler` extends `Cooler`

```java
// Cpu.java
public final class Cpu extends PoweredPart {
    private final Socket socket;
    private final int score;
    ...
    super(id, name, shortName, spec, pricePkr, tdpW);
```

`super(...)` hands the shared values to the parent. The processor itself only keeps what is special about it: its socket and speed score.

### Example: the owner's forms

When the owner adds a part, every form asks for a name, a price and the stock. [PartForm](../src/main/java/com/rigsemble/ui/PartForm.java) does that once. Each child, such as [GpuForm](../src/main/java/com/rigsemble/ui/GpuForm.java), only adds its own fields.

```java
// GpuForm.java
final class GpuForm extends PartForm {
    ...
    @Override
    protected List<FormInput> ownFields() {
        return List.of(watts, length, fans, score);
    }
```

**Why it helps:** the price check is written once and works on all nine forms.

## 4. Polymorphism

**In plain words:** "many forms". The same method call behaves differently depending on the object. If you tell animals to speak, the dog barks and the cat meows, and you don't have to ask which animal it is first.

### Example: running all seven checks

[Compatibility](../src/main/java/com/rigsemble/build/Compatibility.java) keeps a list of seven different checks. One line runs them all. Java calls the right version of `test` for each one.

```java
// Compatibility.java
private final List<CompatibilityRule> rules;
...
return rules.stream().map(r -> r.check(build)).toList();
```

### Example: does the cooler fit?

An air cooler fits if the case has room for its height. A liquid cooler fits if the case has room for its radiator. Both answer the same question, `Cooler.fits(pcCase)`.

```java
// AirCooler.java
@Override
public boolean fits(Case pcCase) {
    return heightMm <= pcCase.maxCoolerMm();
}
```

```java
// LiquidCooler.java
@Override
public boolean fits(Case pcCase) {
    return radiatorMm <= pcCase.maxRadiatorMm();
}
```

[CoolerSpaceRule](../src/main/java/com/rigsemble/build/CoolerSpaceRule.java) just calls `cooler.fits(...)`. It never asks which kind of cooler it has.

**Why it helps:** a new kind of cooler only needs a new class. The check stays the same.

**More examples:**

* `PurposeProfile.score(build)` weighs the parts differently in [GamingProfile](../src/main/java/com/rigsemble/build/GamingProfile.java) and [EditingProfile](../src/main/java/com/rigsemble/build/EditingProfile.java).
* `DeliveryMethod.statusLabel(status)` says "Sent" for most orders, but "Ready to collect" in [StorePickup](../src/main/java/com/rigsemble/order/StorePickup.java).
* `Part.powerDrawW()` is 0 for most parts and the real watts for a `PoweredPart`.

## Where everything is

All code is in `src/main/java/com/rigsemble`.

| Package | What is in it |
| --- | --- |
| `catalog` | The parts and their stock |
| `build` | The PC being built, the seven checks, scores, advice and Auto-build |
| `order` | The cart, orders, delivery methods and checkout details |
| `payment` | Taking a payment |
| `notify` | Confirmation emails |
| `owner` | The owner's password and sign-in |
| `checkout` | Joins orders, stock, payment and email together |
| `storage` | Saving and loading with the SQLite database |
| `ui` | Everything on the screen, made with JavaFX |

Only `ui` and `Launcher` use JavaFX. The rules would work the same in another kind of program.

## Questions a teacher might ask

**1. What is the difference between abstraction and encapsulation?**
Abstraction hides how something works, so that using it is simple. Encapsulation protects data, so that nobody can put it in a wrong state. `PaymentGateway` is abstraction. The private quantity in `StockItem` is encapsulation.

**2. Why is `Part` abstract?**
A shop never sells just "a part". It is always a processor, a case or something else. Making it abstract means `new Part(...)` isn't allowed.

**3. When do you use an interface and when an abstract class?**
An abstract class when the children share code or fields, as with `Part`. An interface when they only share a promise, as with `PaymentGateway`.

**4. What is overriding, and where do you use it?**
A child replaces a method of its parent with its own version, marked `@Override`. `StorePickup` overrides `DeliveryMethod.needsAddress()`, because a customer who collects the PC needs no address.

**5. What is the difference between overriding and overloading?**
Overriding is the same method in a child class. Overloading is several methods with one name but different parameters in the same class. `PartForm` overloads `createPart`: one version takes only an id, and the other also takes the name and price.

**6. Is the method chosen when the program is compiled or when it runs?**
For overriding, when it runs, because only then is it known which object is there. This is called dynamic binding. For overloading, when it is compiled.

**7. Why are some methods `final`?**
So that no child can change them. `CompatibilityRule.check(build)` is final because every check has to wait until its parts are chosen. A child can't skip that.

**8. Where do you use composition instead of inheritance?**
A build has parts, but it isn't a kind of part. So `Build` keeps parts in a field instead of extending `Part`. In the same way, `Cart` has builds, and `StockItem` has a part.

**9. What would you change to add a new check?**
Write one class that extends `CompatibilityRule`, and add it to the list in `Compatibility`. The builder shows it by itself.

**10. Why are `Build` and `Part` immutable?**
Their values never change after they are created. A different choice gives a new object through `Build.with(part)`. So a PC that is already in the cart can't change when the customer goes on building.

**11. Is there still a `switch` on the type of part?**
In two places. `PartRows` turns database rows into objects, and until then there is no object that could decide anything. `OptionBadge` picks the short text on an option card, which belongs to the screen and not to the parts. `Icons` also picks a picture for each category.

**12. How is the owner's password protected?**
It is never stored. `PasswordHash` mixes it with random bytes and scrambles it 600,000 times, and only the result is saved. The same steps can check a password, but can't be run backwards. After five wrong tries, `OwnerAccount.signIn(typed, now)` checks nothing for 30 seconds.
