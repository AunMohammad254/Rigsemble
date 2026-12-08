package com.rigsemble.ui;

import com.rigsemble.checkout.OrderService;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * What the owner's screens share: the tabs, messages, a list on the left, and the chosen item on the right. A subclass
 * says what to load and how to show it.
 */
abstract class OwnerScreen extends PurchaseScreen {

    private static final System.Logger LOG = System.getLogger(OwnerScreen.class.getName());
    private static final double LIST_WIDTH = 500;

    private final AppState state;
    private final AppServices services;
    private final OwnerTabs tabs;
    private final Notice notice = new Notice();
    private final Button reload = new Button("Try again");
    private final VBox details = new VBox(14);
    private boolean busy;

    OwnerScreen(AppState state, Navigator navigator, AppServices services, Screen screen) {
        this.state = state;
        this.services = services;
        tabs = new OwnerTabs(navigator, services.owner(), screen);
        reload.setId("reload");
        reload.getStyleClass().add("secondary");
        reload.setOnAction(e -> load());
        BuilderUi.show(reload, false);
    }

    /** Loads everything from the database and shows it. */
    protected abstract void load();

    protected final void arrangeList(Node... left) {
        VBox leftColumn = new VBox(12, left);
        leftColumn.setMinWidth(LIST_WIDTH);
        leftColumn.setMaxWidth(LIST_WIDTH);
        VBox.setVgrow(left[left.length - 1], Priority.ALWAYS);
        ScrollPane scroll = new ScrollPane(details);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        // Messages are on this side, so that the list never moves.
        VBox right = new VBox(14, notice, reload, scroll);
        HBox.setHgrow(right, Priority.ALWAYS);
        HBox columns = new HBox(20, leftColumn, right);
        VBox.setVgrow(columns, Priority.ALWAYS);
        VBox page = new VBox(14, tabs, columns);
        page.getStyleClass().addAll("purchase-page", "owner-page");
        getChildren().setAll(page);
    }

    protected final OrderService orders() {
        return services.orders();
    }

    protected final AppState state() {
        return state;
    }

    protected final void showDetails(Node... nodes) {
        details.setDisable(false);
        details.getChildren().setAll(nodes);
    }

    /** Runs {@link #load}'s work in the background. If it fails, the owner can try again. */
    protected final <T> void loadInBackground(Callable<T> work, Consumer<T> onLoaded) {
        services.run(state, work, loaded -> {
            if (reload.isVisible()) {
                BuilderUi.show(reload, false);
                notice.clear();
            }
            onLoaded.accept(loaded);
        }, error -> {
            Failures.log(LOG, "Loading the owner's list", error);
            notice.show(Notice.Kind.PROBLEM, "The list couldn't be loaded.");
            BuilderUi.show(reload, true);
        });
    }

    /** Runs one change at a time in the background. The details are off until they are shown again. */
    protected final <T> void change(Callable<T> work, Consumer<T> onSuccess) {
        if (busy) {
            return;
        }
        busy = true;
        details.setDisable(true);
        services.run(state, work, result -> {
            busy = false;
            onSuccess.accept(result);
        }, error -> {
            busy = false;
            // So that they can be used again even if loading fails too.
            details.setDisable(false);
            Failures.log(LOG, "Changing the shop", error);
            showProblem(problemText(error));
            load();
        });
    }

    /** What to tell the owner when a change was refused or failed. */
    protected String problemText(Throwable error) {
        return "That didn't work, so nothing was changed. Please try again.";
    }

    protected final void showSuccess(String message) {
        notice.show(Notice.Kind.SUCCESS, message);
        notice.requestFocus();
    }

    protected final void showProblem(String message) {
        notice.show(Notice.Kind.PROBLEM, message);
        notice.requestFocus();
    }
}
