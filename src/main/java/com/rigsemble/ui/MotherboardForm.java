package com.rigsemble.ui;

import com.rigsemble.catalog.MemoryType;
import com.rigsemble.catalog.Motherboard;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.Socket;

import java.util.List;

final class MotherboardForm extends PartForm {

    private final ChoiceField<Socket> socket = ChoiceField.one("SOCKET", "Socket", List.of(Socket.values()), Socket::name);
    private final ChoiceField<MemoryType> memory =
            ChoiceField.one("MEMORY_TYPE", "Memory type", List.of(MemoryType.values()), MemoryType::name);

    @Override
    protected List<FormInput> ownFields() {
        return List.of(socket, memory);
    }

    @Override
    protected Part createPart(String id, String name, String shortName, long pricePkr) {
        String spec = socket.value() + " · " + memory.value();
        return new Motherboard(id, name, shortName, spec, pricePkr, socket.value(), memory.value());
    }
}
