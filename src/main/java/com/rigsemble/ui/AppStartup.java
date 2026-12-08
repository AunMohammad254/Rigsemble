package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.checkout.OrderService;
import com.rigsemble.notify.EmailSender;
import com.rigsemble.notify.EmailSettings;
import com.rigsemble.payment.MockPaymentGateway;
import com.rigsemble.storage.CatalogRepository;
import com.rigsemble.storage.Database;
import com.rigsemble.storage.OrderRepository;
import com.rigsemble.storage.StorageException;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.sqlite.NativeLibraryNotFoundException;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Opens the data folder in the background and then shows the app, or says what is wrong and offers Try again.
 * Use it on the JavaFX thread only.
 */
final class AppStartup implements AutoCloseable {

    enum Phase { OPENING, READY, ALREADY_OPEN, CANT_OPEN, COULDNT_START }

    private static final System.Logger LOG = System.getLogger(AppStartup.class.getName());

    /** The email settings to use, or the name of the one that is invalid. Neither if there is no settings file. */
    record Email(Optional<EmailSettings> settings, Optional<String> problem) {
    }

    private record Opened(Catalog catalog, PurchaseServices services) {
    }

    /** Opening is usually quicker than this, so the loading text doesn't flash. */
    private static final Duration LOADING_DELAY = Duration.millis(250);
    private static final Pattern SETTING_NAME = Pattern.compile("^Email setting '(\\w+)'");

    private final Path folder;
    private final Path dataFile;
    private final MockPaymentGateway gateway;
    private final StackPane host;
    private final Function<Path, Database> openDatabase;
    private final BiConsumer<AppState, PurchaseServices> showApp;
    private final Function<Catalog, AppState> newState;
    private final ReadOnlyObjectWrapper<Phase> phase = new ReadOnlyObjectWrapper<>(this, "phase");

    private AppState state;
    private PurchaseServices services;
    private boolean closed;

    /**
     * @param folder       holds the database, {@code email.properties}, the outbox and the lock file
     * @param host         shows the loading text and the problems
     * @param openDatabase runs in the background
     * @param showApp      replaces the content of {@code host} with the app
     */
    AppStartup(Path folder, MockPaymentGateway gateway, StackPane host, Function<Path, Database> openDatabase,
               BiConsumer<AppState, PurchaseServices> showApp) {
        this(folder, gateway, host, openDatabase, showApp, AppState::new);
    }

    /** @param newState creates the state of the app. Tests use it to make that step fail. */
    AppStartup(Path folder, MockPaymentGateway gateway, StackPane host, Function<Path, Database> openDatabase,
               BiConsumer<AppState, PurchaseServices> showApp, Function<Catalog, AppState> newState) {
        this.folder = folder.toAbsolutePath();
        this.dataFile = this.folder.resolve("rigsemble.db");
        this.gateway = gateway;
        this.host = host;
        this.openDatabase = openDatabase;
        this.showApp = showApp;
        this.newState = newState;
    }

    ReadOnlyObjectProperty<Phase> phaseProperty() {
        return phase.getReadOnlyProperty();
    }

    /** Starts opening. Try again calls it too. */
    void open() {
        if (closed || phase.get() == Phase.OPENING || phase.get() == Phase.READY) {
            return;
        }
        showLoading();
        phase.set(Phase.OPENING);
        Thread.ofPlatform().daemon().name("rigsemble-startup").start(() -> {
            Runnable next;
            try {
                next = openFolder().<Runnable>map(opened -> () -> ready(opened)).orElse(this::alreadyOpen);
            } catch (Throwable e) {
                // Errors too: otherwise the loading text would stay forever.
                next = () -> failed(e);
            }
            Platform.runLater(next);
        });
    }

    /** Stops background work and frees the folder for another app once that work has ended. */
    @Override
    public void close() {
        closed = true;
        if (state != null) {
            state.close();
            services.lock().close();
        }
    }

    /** Blocking. Empty if another app is using the folder. */
    private Optional<Opened> openFolder() throws IOException {
        InstanceLock lock = InstanceLock.tryAcquire(folder).orElse(null);
        if (lock == null) {
            return Optional.empty();
        }
        boolean opened = false;
        try {
            Database database = openDatabase.apply(dataFile);
            Catalog catalog = loadCatalog(database);
            Email email = readEmail(folder.resolve("email.properties"));
            Path outbox = folder.resolve("outbox");
            OrderService orders = new OrderService(new OrderRepository(database), gateway,
                    EmailSender.from(email.settings(), outbox));
            Opened result = new Opened(catalog, new PurchaseServices(orders, gateway, lock, outbox, email.problem()));
            opened = true;
            return Optional.of(result);
        } finally {
            if (!opened) {
                lock.close();
            }
        }
    }

    private Catalog loadCatalog(Database database) {
        try {
            Catalog catalog = new CatalogRepository(database).load();
            // Fails if a category has no parts.
            Build.starter(catalog);
            return catalog;
        } catch (IllegalArgumentException e) {
            throw new StorageException("find every kind of part", dataFile, e);
        }
    }

    /** Invalid settings don't stop the app. Only the setting's name is kept, because a value could be a password. */
    static Email readEmail(Path file) {
        try {
            return new Email(EmailSettings.load(file), Optional.empty());
        } catch (IOException | RuntimeException e) {
            Failures.log(LOG, "Reading the email settings", e);
            Matcher setting = SETTING_NAME.matcher(String.valueOf(e.getMessage()));
            String name = setting.find() ? setting.group(1) : file.getFileName().toString();
            return new Email(Optional.empty(), Optional.of(name));
        }
    }

    private void ready(Opened opened) {
        InstanceLock lock = opened.services().lock();
        if (closed) {
            lock.close();
            return;
        }
        AppState created = null;
        try {
            created = newState.apply(opened.catalog());
            showApp.accept(created, opened.services());
        } catch (RuntimeException | Error e) {
            if (created != null) {
                created.close();
            }
            lock.close();
            failed(e);
            return;
        }
        state = created;
        services = opened.services();
        phase.set(Phase.READY);
        state.runAsync(() -> lock.run(() -> {
            services.orders().sendWaitingEmails();
            return null;
        }), done -> { }, error ->
                // They stay waiting until the next start.
                Failures.log(LOG, "Sending waiting emails", error));
    }

    private void alreadyOpen() {
        showProblem("Rigsemble is already open", null,
                "Use the window that is open, or close it and try again.");
        phase.set(Phase.ALREADY_OPEN);
    }

    private void failed(Throwable error) {
        Failures.log(LOG, "Startup", error);
        if (!isAboutTheData(error)) {
            showProblem("Rigsemble couldn't start", null,
                    "Try again. If it keeps happening, restart your computer or install Rigsemble again.");
            phase.set(Phase.COULDNT_START);
            return;
        }
        // Without a cause, the message was written for the customer: the file is from a newer Rigsemble.
        boolean explained = error instanceof StorageException && error.getCause() == null;
        showProblem("Rigsemble can't open its data file", dataFile.toString(), explained ? error.getMessage()
                : "The file may be damaged, or another program may be using it.");
        phase.set(Phase.CANT_OPEN);
    }

    /** The storage layer also reports a database library that can't be loaded, which isn't the file's fault. */
    private static boolean isAboutTheData(Throwable error) {
        if (!(error instanceof StorageException || error instanceof IOException)) {
            return false;
        }
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof LinkageError || cause instanceof NativeLibraryNotFoundException) {
                return false;
            }
        }
        return true;
    }

    private void showLoading() {
        Label loading = new Label("Opening Rigsemble…");
        loading.getStyleClass().add("muted");
        loading.setVisible(false);
        PauseTransition delay = new PauseTransition(LOADING_DELAY);
        delay.setOnFinished(e -> loading.setVisible(true));
        host.getChildren().setAll(loading);
        delay.play();
    }

    private void showProblem(String title, String path, String help) {
        if (closed) {
            return;
        }
        VBox box = new VBox(12);
        PurchaseScreen.addStylesheet(box);
        box.getStyleClass().addAll("panel", "startup-problem");
        box.setAlignment(Pos.TOP_LEFT);
        box.setMaxSize(560, Region.USE_PREF_SIZE);
        box.getChildren().add(BuilderUi.wrappingLabel(title, "title"));
        if (path != null) {
            box.getChildren().add(BuilderUi.wrappingLabel(path, "file-path"));
        }
        box.getChildren().add(BuilderUi.wrappingLabel(help, "muted"));
        Button tryAgain = new Button("Try again");
        tryAgain.setId("try-again");
        tryAgain.getStyleClass().add("primary");
        tryAgain.setDefaultButton(true);
        tryAgain.setAccessibleHelp(title + ". " + (path == null ? "" : path + ". ") + help);
        tryAgain.setOnAction(e -> open());
        box.getChildren().add(tryAgain);
        host.getChildren().setAll(box);
        tryAgain.requestFocus();
    }
}
