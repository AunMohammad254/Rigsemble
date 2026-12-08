package com.rigsemble.ui;

import com.rigsemble.owner.OwnerAccount;
import com.rigsemble.owner.SignInResult;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Where the owner signs in, or chooses the password the first time. */
final class OwnerSignInScreen extends PurchaseScreen {

    private static final System.Logger LOG = System.getLogger(OwnerSignInScreen.class.getName());
    private static final double WIDTH = 420;

    private final AppState state;
    private final Navigator navigator;
    private final AppServices services;
    private final FormField password = new FormField("OWNER_PASSWORD", "Password", "", new PasswordField());
    private final FormField again = new FormField("OWNER_PASSWORD_AGAIN", "The same password again", "", new PasswordField());
    private final Button action = new Button();
    private final Notice notice = new Notice();
    private final VBox card = new VBox(16);
    private final Timeline countdown = new Timeline();

    OwnerSignInScreen(AppState state, Navigator navigator, AppServices services) {
        this.state = state;
        this.navigator = navigator;
        this.services = services;
        action.setId("owner-sign-in");
        action.getStyleClass().addAll("primary", "main-action");
        action.setMaxWidth(Double.MAX_VALUE);
        card.getStyleClass().addAll("panel", "sign-in-card");
        card.setMaxSize(WIDTH, USE_PREF_SIZE);
        getStyleClass().add("sign-in");
        getChildren().add(card);
        sceneProperty().addListener((o, was, now) -> {
            if (now == null) {
                countdown.stop();
            }
        });
        open();
    }

    private void open() {
        services.run(state, services.owner()::hasAccount, hasAccount -> {
            if (hasAccount) {
                showSignIn();
            } else {
                showFirstTime();
            }
        }, error -> {
            Failures.log(LOG, "Opening the sign-in screen", error);
            notice.show(Notice.Kind.PROBLEM, "Sign-in can't be opened right now.");
            action.setText("Try again");
            action.setOnAction(e -> open());
            card.getChildren().setAll(BuilderUi.wrappingLabel("Owner", "title"), notice, action);
        });
    }

    private void showSignIn() {
        arrange("Owner sign-in", "Orders and parts are only for the owner of this shop.", "Sign in", this::signIn);
        card.getChildren().setAll(card.getChildren().stream().filter(node -> node != again).toList());
    }

    private void showFirstTime() {
        arrange("Choose the owner's password", "You need it to see orders and change parts. It can't be recovered, so keep"
                + " it somewhere safe. Use at least " + OwnerAccount.MIN_PASSWORD_LENGTH + " characters.", "Save password", this::create);
    }

    private void arrange(String title, String text, String actionText, Runnable onAction) {
        notice.clear();
        action.setText(actionText);
        action.setOnAction(e -> onAction.run());
        password.input().setOnAction(e -> onAction.run());
        again.input().setOnAction(e -> onAction.run());
        card.getChildren().setAll(BuilderUi.wrappingLabel(title, "title"), BuilderUi.wrappingLabel(text, "muted"),
                password, again, notice, action);
        focusPassword();
    }

    private void create() {
        String first = password.input().getText();
        boolean tooShort = first.length() < OwnerAccount.MIN_PASSWORD_LENGTH;
        boolean different = !first.equals(again.input().getText());
        if (!tooShort && !different) {
            password.showError(null);
            again.showError(null);
            check(typed -> {
                services.owner().create(typed);
                return new SignInResult(SignInResult.Outcome.OK, 0);
            });
            return;
        }
        clear();
        password.showError(tooShort ? "Use at least " + OwnerAccount.MIN_PASSWORD_LENGTH + " characters" : null);
        again.showError(!tooShort ? "The two passwords are different. Type both again." : null);
        focusPassword();
    }

    private void signIn() {
        password.showError(password.input().getText().isEmpty() ? "Enter your password" : null);
        if (password.hasError()) {
            focusPassword();
        } else {
            check(services.owner()::signIn);
        }
    }

    private interface Try {
        SignInResult run(char[] password);
    }

    /** Checks the password in the background, because that is slow on purpose. */
    private void check(Try attempt) {
        if (action.isDisabled()) {
            return;
        }
        char[] typed = password.input().getText().toCharArray();
        clear();
        setBusy(true);
        notice.show(Notice.Kind.PLAIN, "Checking…");
        Callable<SignInResult> work = () -> {
            try {
                return attempt.run(typed);
            } finally {
                Arrays.fill(typed, ' ');
            }
        };
        Consumer<SignInResult> answer = result -> {
            if (getScene() == null) {
                // The owner went elsewhere meanwhile, so nobody expects to be signed in.
                services.owner().signOut();
                return;
            }
            switch (result.outcome()) {
                case OK -> navigator.show(Screen.OWNER_ORDERS);
                case WRONG -> {
                    setBusy(false);
                    notice.show(Notice.Kind.PROBLEM, "That password isn't right.");
                    focusPassword();
                }
                case WAIT -> waitFor(result.waitSeconds());
            }
        };
        services.run(state, work, answer, error -> {
            Failures.log(LOG, "Signing in", error);
            setBusy(false);
            notice.show(Notice.Kind.PROBLEM, "Signing in didn't work. Please try again.");
            focusPassword();
        });
    }

    private void waitFor(long seconds) {
        setBusy(true);
        showWait(seconds);
        long[] left = {seconds};
        countdown.getKeyFrames().setAll(new KeyFrame(Duration.seconds(1), e -> showWait(--left[0])));
        countdown.setCycleCount((int) seconds);
        countdown.setOnFinished(e -> {
            setBusy(false);
            notice.clear();
            focusPassword();
        });
        countdown.playFromStart();
    }

    private void showWait(long seconds) {
        notice.show(Notice.Kind.PROBLEM,
                "Too many wrong tries. Try again in " + seconds + (seconds == 1 ? " second." : " seconds."));
    }

    private void setBusy(boolean busy) {
        if (busy) {
            // Before the focused control is turned off, so that focus doesn't jump somewhere else.
            notice.requestFocus();
        }
        password.setDisable(busy);
        again.setDisable(busy);
        action.setDisable(busy);
    }

    private void clear() {
        password.input().clear();
        again.input().clear();
    }

    private void focusPassword() {
        if (getScene() != null && !CartPanel.isOpenAround(getScene().getFocusOwner())) {
            password.input().requestFocus();
        }
    }
}
