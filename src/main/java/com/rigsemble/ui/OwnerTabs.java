package com.rigsemble.ui;

import com.rigsemble.owner.OwnerSession;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;

/** The links between the owner's screens, and "Sign out". */
final class OwnerTabs extends HBox {

    private final Navigator navigator;

    OwnerTabs(Navigator navigator, OwnerSession session, Screen current) {
        super(8);
        this.navigator = navigator;
        setAlignment(Pos.CENTER_LEFT);
        Button signOut = new Button("Sign out");
        signOut.setId("sign-out");
        signOut.getStyleClass().add("secondary");
        signOut.setOnAction(e -> {
            session.signOut();
            navigator.show(Screen.BUILDER);
        });
        getChildren().addAll(tab("Orders", "tab-orders", Screen.OWNER_ORDERS, current),
                tab("Parts", "tab-parts", Screen.OWNER_PARTS, current), BuilderUi.spacer(), signOut);
    }

    private Button tab(String text, String id, Screen screen, Screen current) {
        Button tab = new Button(text);
        tab.setId(id);
        tab.getStyleClass().add("owner-tab");
        BuilderUi.toggle(tab, "current", screen == current);
        tab.setAccessibleText(text + (screen == current ? ", current page" : ""));
        tab.setOnAction(e -> navigator.show(screen));
        return tab;
    }
}
