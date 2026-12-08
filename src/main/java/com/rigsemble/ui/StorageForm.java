package com.rigsemble.ui;

import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.Storage;

import java.util.List;

/** Storage fits in every PC, so it has nothing to measure. */
final class StorageForm extends PartForm {

    private final RequiredField description =
            new RequiredField("DESCRIPTION", "Short description", "NVMe Gen4 · 5,150 MB/s");

    @Override
    protected List<FormInput> ownFields() {
        return List.of(description);
    }

    @Override
    protected Part createPart(String id, String name, String shortName, long pricePkr) {
        return new Storage(id, name, shortName, description.text(), pricePkr);
    }
}
