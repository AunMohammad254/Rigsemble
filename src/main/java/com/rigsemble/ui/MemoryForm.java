package com.rigsemble.ui;

import com.rigsemble.catalog.Memory;
import com.rigsemble.catalog.MemoryType;
import com.rigsemble.catalog.Part;

import java.util.List;

final class MemoryForm extends PartForm {

    private final ChoiceField<MemoryType> type =
            ChoiceField.one("MEMORY_TYPE", "Memory type", List.of(MemoryType.values()), MemoryType::name);
    private final NumberField capacity = new NumberField("CAPACITY", "Size in GB", "32", 1, 1024);
    private final NumberField score = new NumberField("SCORE", "Speed from 1 to 100 (32GB DDR5-6000 is 72)", "72", 1, 100);

    @Override
    protected List<FormInput> ownFields() {
        return List.of(type, capacity, score);
    }

    @Override
    protected Part createPart(String id, String name, String shortName, long pricePkr) {
        String spec = capacity.value() + "GB · " + type.value();
        return new Memory(id, name, shortName, spec, pricePkr, type.value(), capacity.value(), score.value());
    }
}
