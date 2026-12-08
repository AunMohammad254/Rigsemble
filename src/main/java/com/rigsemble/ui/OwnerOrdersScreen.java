package com.rigsemble.ui;

import javafx.scene.layout.VBox;

/** The owner's list of orders. */
final class OwnerOrdersScreen extends PurchaseScreen {

    OwnerOrdersScreen(AppState state, Navigator navigator, AppServices services) {
        getChildren().setAll(new VBox(new OwnerTabs(navigator, services.owner(), Screen.OWNER_ORDERS)));
    }
}
