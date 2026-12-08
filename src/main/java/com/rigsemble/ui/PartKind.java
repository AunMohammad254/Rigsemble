package com.rigsemble.ui;

import com.rigsemble.catalog.Category;

import java.util.Arrays;
import java.util.function.Supplier;

/** The kinds of part the owner can add, each with its own form. */
enum PartKind {
    CPU("Processor", Category.CPU, CpuForm::new),
    AIR_COOLER("Air cooler", Category.COOLER, AirCoolerForm::new),
    LIQUID_COOLER("Liquid cooler", Category.COOLER, LiquidCoolerForm::new),
    GPU("Graphics card", Category.GPU, GpuForm::new),
    MOTHERBOARD("Motherboard", Category.MOTHERBOARD, MotherboardForm::new),
    MEMORY("Memory", Category.MEMORY, MemoryForm::new),
    STORAGE("Storage", Category.STORAGE, StorageForm::new),
    POWER_SUPPLY("Power supply", Category.PSU, PowerSupplyForm::new),
    CASE("Case", Category.CASE, CaseForm::new);

    private final String label;
    private final Category category;
    private final Supplier<PartForm> form;

    PartKind(String label, Category category, Supplier<PartForm> form) {
        this.label = label;
        this.category = category;
        this.form = form;
    }

    static PartKind of(Category category) {
        return Arrays.stream(values()).filter(kind -> kind.category == category).findFirst().orElseThrow();
    }

    String label() {
        return label;
    }

    PartForm newForm() {
        return form.get().arrange();
    }
}
