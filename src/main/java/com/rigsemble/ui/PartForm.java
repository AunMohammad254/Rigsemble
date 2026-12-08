package com.rigsemble.ui;

import com.rigsemble.catalog.IncompletePart;
import com.rigsemble.catalog.Part;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/**
 * The form for a new part. The name, price and stock are the same for every part, so they are written once here. Each
 * subclass adds only the fields its own kind of part needs and creates that part.
 */
abstract class PartForm extends VBox {

    /** Longer names don't fit in the picture of the PC. */
    private static final int MAX_SHORT_NAME = 20;

    private final RequiredField name = new RequiredField("NAME", "Name", "");
    private final NumberField price = NumberField.price();
    private final NumberField stock = NumberField.stock();
    private final List<FormInput> inputs = new ArrayList<>();

    PartForm() {
        super(14);
        getStyleClass().add("part-form");
    }

    /** The fields that only this kind of part has. */
    protected abstract List<FormInput> ownFields();

    /** Creates the part from its own fields and the shared values. Only called when every field is right. */
    protected abstract Part createPart(String id, String name, String shortName, long pricePkr);

    /** Puts the fields on the form. A separate step, because a subclass has its fields only after this constructor. */
    final PartForm arrange() {
        inputs.add(name);
        inputs.addAll(ownFields());
        inputs.add(price);
        inputs.add(stock);
        getChildren().setAll(inputs);
        return this;
    }

    /** Fills in what is already known. */
    final void show(IncompletePart part) {
        name.input().setText(part.name());
        price.setValue(part.pricePkr());
        stock.setValue(part.quantity());
    }

    /** Shows every mistake beside its field and goes to the first one. Returns whether there are none. */
    final boolean check() {
        List<FormInput> wrong = inputs.stream().filter(input -> !input.check()).toList();
        if (!wrong.isEmpty()) {
            wrong.getFirst().focusInput();
        }
        return wrong.isEmpty();
    }

    /** Only after {@link #check()}, like {@link #stock()}. */
    final Part createPart(String id) {
        String full = name.text();
        String shortName = full.length() <= MAX_SHORT_NAME ? full : full.substring(0, MAX_SHORT_NAME - 1).strip() + "…";
        return createPart(id, full, shortName, price.value());
    }

    final int stock() {
        return stock.value();
    }
}
