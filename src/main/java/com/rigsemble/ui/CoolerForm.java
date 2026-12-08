package com.rigsemble.ui;

import com.rigsemble.catalog.Socket;

import java.util.List;
import java.util.Set;

/** What the forms for both kinds of cooler share. */
abstract class CoolerForm extends PartForm {

    private final NumberField cooling = new NumberField("COOLING", "Cools processors up to (watts)", "220", 1, 1000);
    private final ChoiceField<Socket> sockets =
            ChoiceField.atLeastOne("SOCKETS", "Sockets it fits", List.of(Socket.values()), Socket::name);

    /** The measurement that decides whether it fits in a case. */
    protected abstract NumberField size();

    @Override
    protected final List<FormInput> ownFields() {
        return List.of(cooling, sockets, size());
    }

    protected final int coolingW() {
        return cooling.value();
    }

    protected final Set<Socket> sockets() {
        return Set.copyOf(sockets.values());
    }
}
