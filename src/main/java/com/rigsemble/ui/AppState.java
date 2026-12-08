package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.build.PurposeProfile;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.Part;
import com.rigsemble.order.Cart;
import javafx.application.Platform;
import javafx.beans.property.LongProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleObjectProperty;

import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * What the screens share. Use it on the JavaFX thread only.
 * It outlives every screen, so screens must listen to it through weak listeners.
 */
public final class AppState implements AutoCloseable {

    private static final long STARTING_BUDGET_PKR = 650_000;

    private final ReadOnlyObjectWrapper<Inventory> inventory = new ReadOnlyObjectWrapper<>(this, "inventory");
    private Catalog catalog;
    private final Cart cart = new Cart();
    private final ObjectProperty<Build> build = new SimpleObjectProperty<>(this, "build", Build.empty());
    private final ObjectProperty<PurposeProfile> purpose = new SimpleObjectProperty<>(this, "purpose", PurposeProfile.GAMING);
    private final LongProperty budgetPkr = new SimpleLongProperty(this, "budgetPkr", STARTING_BUDGET_PKR);
    private final ObjectProperty<Category> activeCategory =
            new SimpleObjectProperty<>(this, "activeCategory", Category.CPU);
    private final ReadOnlyIntegerWrapper cartItemCount = new ReadOnlyIntegerWrapper(this, "cartItemCount", 0);
    private OptionalLong currentOrderId = OptionalLong.empty();

    private final ExecutorService background =
            Executors.newCachedThreadPool(Thread.ofPlatform().daemon().name("rigsemble-", 1).factory());
    private volatile boolean closed;

    public AppState(Inventory inventory) {
        this.catalog = inventory.visibleCatalog();
        this.inventory.set(inventory);
    }

    /** The parts customers can see, including those that are sold out. */
    public Catalog catalog() {
        return catalog;
    }

    /** The parts customers can buy now. */
    public Catalog available() {
        return catalog.where(inventory()::isAvailable);
    }

    /** The parts and their stock, as of the last {@link #refresh}. */
    public Inventory inventory() {
        return inventory.get();
    }

    public ReadOnlyObjectProperty<Inventory> inventoryProperty() {
        return inventory.getReadOnlyProperty();
    }

    /**
     * Shows new prices and stock. The current build gets the new prices and loses parts that customers can't see any
     * more. Builds in the cart stay as they are.
     */
    public void refresh(Inventory now) {
        catalog = now.visibleCatalog();
        Build updated = Build.empty();
        for (Part part : getBuild().parts()) {
            updated = catalog.find(part.id()).map(updated::with).orElse(updated);
        }
        setBuild(updated);
        // After the build, because a build that only has new prices equals the old one and its listeners aren't told.
        // Null first, so that listeners also hear about changes inside the same object.
        inventory.set(null);
        inventory.set(now);
    }

    /** Puts a part in the build. If there was none of its kind, the next kind that is missing is up. */
    public void choose(Part part) {
        boolean wasMissing = !getBuild().has(part.category());
        setBuild(getBuild().with(part));
        List<Category> missing = getBuild().missing();
        setActiveCategory(!wasMissing || missing.isEmpty() ? part.category()
                : missing.stream().filter(next -> next.compareTo(part.category()) > 0).findFirst()
                        .orElse(missing.getFirst()));
    }

    /** Takes everything out of the case. */
    public void startOver() {
        setBuild(Build.empty());
        setActiveCategory(Category.values()[0]);
    }

    public ObjectProperty<Build> buildProperty() {
        return build;
    }

    public Build getBuild() {
        return build.get();
    }

    public void setBuild(Build value) {
        build.set(value);
    }

    public ObjectProperty<PurposeProfile> purposeProperty() {
        return purpose;
    }

    public PurposeProfile getPurpose() {
        return purpose.get();
    }

    public void setPurpose(PurposeProfile value) {
        purpose.set(value);
    }

    public LongProperty budgetPkrProperty() {
        return budgetPkr;
    }

    public long getBudgetPkr() {
        return budgetPkr.get();
    }

    public void setBudgetPkr(long value) {
        budgetPkr.set(value);
    }

    public ObjectProperty<Category> activeCategoryProperty() {
        return activeCategory;
    }

    public Category getActiveCategory() {
        return activeCategory.get();
    }

    public void setActiveCategory(Category value) {
        activeCategory.set(value);
    }

    /** The cart. Call {@link #cartChanged()} after changing it. */
    public Cart cart() {
        return cart;
    }

    /** Tells the app that the cart's contents changed. */
    public void cartChanged() {
        cartItemCount.set(cart.itemCount());
    }

    /** The number of items in the cart, as of the last {@link #cartChanged()}. */
    public ReadOnlyIntegerProperty cartItemCountProperty() {
        return cartItemCount.getReadOnlyProperty();
    }

    /** The unpaid order being checked out, if there is one. */
    public OptionalLong currentOrderId() {
        return currentOrderId;
    }

    public void setCurrentOrderId(long orderId) {
        currentOrderId = OptionalLong.of(orderId);
    }

    public void clearCurrentOrderId() {
        currentOrderId = OptionalLong.empty();
    }

    /**
     * Runs slow work on a background thread, then exactly one of the callbacks on the JavaFX thread.
     * Once this state is closed, new work is ignored and no callback runs.
     */
    public <T> void runAsync(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        if (closed) {
            return;
        }
        background.execute(() -> {
            Runnable callback;
            try {
                T result = work.call();
                callback = () -> onSuccess.accept(result);
            } catch (Throwable error) {
                callback = () -> onError.accept(error);
            }
            if (!closed) {
                Runnable finalCallback = callback;
                Platform.runLater(() -> {
                    if (!closed) {
                        finalCallback.run();
                    }
                });
            }
        });
    }

    /** Interrupts background work and stops its threads. */
    @Override
    public void close() {
        closed = true;
        background.shutdownNow();
    }
}
