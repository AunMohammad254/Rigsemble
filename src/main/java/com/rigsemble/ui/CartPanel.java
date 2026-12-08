package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.catalog.Part;
import com.rigsemble.order.Cart;
import com.rigsemble.order.CartLine;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The cart, which slides in from the right over the current screen. It fills the window: the part beside the panel
 * dims the screen and closes the cart when clicked. Lives as long as the window.
 */
final class CartPanel extends StackPane {

    private static final double WIDTH = 400;
    private static final Duration SLIDE_TIME = Duration.millis(250);
    private static final Interpolator EASE = Interpolator.SPLINE(0.2, 0.8, 0.2, 1);

    private final AppState state;
    private final Region scrim = new Region();
    private final VBox panel = new VBox(14);
    private final Button close = new Button("", Icons.X.node(16));
    private final VBox rows = new VBox(8);
    private final Label empty = BuilderUi.wrappingLabel("Your cart is empty.", "cart-empty", "muted");
    private final Notice shortage = new Notice();
    private final Label subtotal = new Label();
    private final HBox subtotalRow;
    private final Button checkout = new Button("Checkout");
    private final Timeline slide = new Timeline();
    private boolean open;

    CartPanel(AppState state, Runnable onCheckout) {
        this.state = state;
        PurchaseScreen.addStylesheet(this);
        setVisible(false);

        scrim.setId("cart-scrim");
        scrim.setOnMouseClicked(e -> close(false));

        close.setId("cart-close");
        close.getStyleClass().add("icon-button");
        close.setAccessibleText("Close cart");
        close.setOnAction(e -> close());
        VBox titles = new VBox(3, BuilderUi.wrappingLabel("Cart", "cart-title"),
                BuilderUi.wrappingLabel("Your builds · sample prices", "small", "muted"));
        HBox.setHgrow(titles, Priority.ALWAYS);

        StackPane content = new StackPane(rows, empty);
        content.setAlignment(Pos.TOP_CENTER);
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Label subtotalName = new Label("Subtotal");
        subtotalName.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(subtotalName, Priority.ALWAYS);
        subtotalRow = new HBox(subtotalName, subtotal);
        subtotalRow.getStyleClass().add("total-row");

        checkout.setId("cart-checkout");
        checkout.getStyleClass().addAll("primary", "main-action");
        checkout.setMaxWidth(Double.MAX_VALUE);
        checkout.setOnAction(e -> {
            hide();
            onCheckout.run();
        });

        panel.setId("cart-panel");
        panel.setMinWidth(WIDTH);
        panel.setMaxWidth(WIDTH);
        panel.getChildren().addAll(new HBox(10, titles, close), scroll, shortage, subtotalRow, checkout);
        StackPane.setAlignment(panel, Pos.CENTER_RIGHT);
        getChildren().addAll(scrim, panel);

        addEventFilter(KeyEvent.KEY_PRESSED, this::keepKeysInside);
        refresh();
    }

    boolean isOpen() {
        return open;
    }

    /** Whether the node is inside a cart that is open. */
    static boolean isOpenAround(Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n instanceof CartPanel cart) {
                return cart.open;
            }
        }
        return false;
    }

    void open() {
        if (open) {
            return;
        }
        open = true;
        rows.getChildren().setAll(state.cart().lines().stream().map(Row::new).toList());
        refresh();
        if (!isVisible()) {
            panel.setTranslateX(WIDTH);
            scrim.setOpacity(0);
        }
        setVisible(true);
        setMouseTransparent(false);
        slideTo(0, 1);
        BuilderUi.focus(close, BuilderUi.showsRing(getScene().getFocusOwner()));
    }

    /** Closes the cart, if it is open, and puts focus back on the cart button. */
    void close() {
        close(BuilderUi.showsRing(getScene().getFocusOwner()));
    }


    private void close(boolean ring) {
        if (open) {
            hide();
            Node button = getScene().lookup("#open-cart");
            if (button != null) {
                BuilderUi.focus(button, ring);
            }
        }
    }

    private void hide() {
        open = false;
        setMouseTransparent(true);
        slideTo(WIDTH, 0);
    }

    private void slideTo(double x, double dim) {
        slide.stop();
        if (Platform.getPreferences().isReducedMotion()) {
            panel.setTranslateX(x);
            scrim.setOpacity(dim);
            setVisible(open);
            return;
        }
        slide.getKeyFrames().setAll(new KeyFrame(SLIDE_TIME, e -> setVisible(open),
                new KeyValue(panel.translateXProperty(), x, EASE), new KeyValue(scrim.opacityProperty(), dim, EASE)));
        slide.playFromStart();
    }

    private void keepKeysInside(KeyEvent e) {
        if (!open) {
            return;
        }
        switch (e.getCode()) {
            case ESCAPE -> {
                close(true);
                e.consume();
            }
            case TAB -> {
                Node last = checkout.isDisabled() ? close : checkout;
                if (getScene().getFocusOwner() == (e.isShiftDown() ? close : last)) {
                    BuilderUi.focus(e.isShiftDown() ? last : close, true);
                    e.consume();
                }
            }
            // Buttons use the arrow keys to move focus, which could leave the cart.
            case UP, DOWN, LEFT, RIGHT -> e.consume();
            default -> { }
        }
    }

    private void refresh() {
        boolean isEmpty = state.cart().lines().isEmpty();
        BuilderUi.show(empty, isEmpty);
        BuilderUi.show(subtotalRow, !isEmpty);
        subtotal.setText(Money.format(state.cart().subtotalPkr()));
        List<Part> missing = state.inventory().shortages(state.cart().partCounts());
        if (missing.isEmpty()) {
            shortage.clear();
        } else {
            shortage.show(Notice.Kind.PROBLEM, "There aren't enough of these parts for your cart: "
                    + missing.stream().map(Part::name).collect(Collectors.joining(", ")));
        }
        checkout.setDisable(isEmpty || !missing.isEmpty());
        // Builds can share parts, so a change to one can affect the others.
        rows.getChildren().forEach(row -> ((Row) row).show());
    }

    /** One build. It is updated in place, so the button being used keeps focus. */
    private final class Row extends HBox {

        private final UUID id;
        private final String name;
        private final Label price = new Label();
        private final Label quantity = new Label();
        private final Button fewer = new Button("", Icons.MINUS.node(12));
        private final Button more = new Button("", Icons.PLUS.node(12));
        private final Button remove = new Button("Remove");
        private final Label noMore = BuilderUi.wrappingLabel("No more in stock", "small", "muted");

        Row(CartLine line) {
            super(12);
            id = line.id();
            name = line.name();
            getStyleClass().add("cart-line");

            StackPane picture = new StackPane(Icons.DESKTOP_TOWER.node(24));
            picture.getStyleClass().add("cart-picture");

            Label title = BuilderUi.wrappingLabel(name, "cart-line-name");
            title.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(title, Priority.ALWAYS);
            price.setMinWidth(USE_PREF_SIZE);
            String parts = line.build().parts().stream().map(Part::name).collect(Collectors.joining(" · "));

            fewer.getStyleClass().addAll("icon-button", "quantity-fewer");
            fewer.setOnAction(e -> changeQuantity(-1));
            more.getStyleClass().addAll("icon-button", "quantity-more");
            more.setOnAction(e -> changeQuantity(1));
            quantity.getStyleClass().add("quantity");
            remove.getStyleClass().addAll("ghost", "cart-remove");
            remove.setAccessibleText("Remove " + name);
            remove.setOnAction(e -> remove());
            Region space = new Region();
            HBox.setHgrow(space, Priority.ALWAYS);
            HBox controls = new HBox(6, fewer, quantity, more, space, remove);
            controls.setAlignment(Pos.CENTER_LEFT);

            VBox text = new VBox(6, new HBox(10, title, price),
                    BuilderUi.wrappingLabel(parts, "small", "muted"), controls, noMore);
            HBox.setHgrow(text, Priority.ALWAYS);
            getChildren().addAll(picture, text);
            show();
        }

        private void show() {
            CartLine line = line();
            int count = line.quantity();
            price.setText(Money.format(line.totalPkr()));
            quantity.setText(String.valueOf(count));
            fewer.setAccessibleText("One fewer " + name + ", now " + count);
            more.setAccessibleText("One more " + name + ", now " + count);
            turnOff(fewer, count <= Cart.MIN_QUANTITY, more);
            boolean soldOut = !state.inventory().shortages(state.cart().partCountsWith(line.build())).isEmpty();
            BuilderUi.show(noMore, soldOut && count < Cart.MAX_QUANTITY);
            turnOff(more, count >= Cart.MAX_QUANTITY || soldOut, fewer);
        }

        /** A button that is turned off first passes its focus to the other one. */
        private void turnOff(Button button, boolean off, Button other) {
            if (off && getScene() != null && getScene().getFocusOwner() == button) {
                other.setDisable(false);
                BuilderUi.focus(other, BuilderUi.showsRing(button));
            }
            button.setDisable(off);
        }

        private void changeQuantity(int by) {
            state.cart().setQuantity(id, line().quantity() + by);
            refresh();
            state.cartChanged();
        }

        private CartLine line() {
            return state.cart().lines().stream().filter(l -> l.id().equals(id)).findFirst().orElseThrow();
        }

        private void remove() {
            List<Node> all = rows.getChildren();
            int index = all.indexOf(this);
            boolean ring = BuilderUi.showsRing(remove);
            all.remove(this);
            state.cart().remove(id);
            refresh();
            BuilderUi.focus(
                    all.isEmpty() ? close : ((Row) all.get(Math.min(index, all.size() - 1))).remove, ring);
            state.cartChanged();
        }
    }
}
