package com.rigsemble.ui;

import com.rigsemble.catalog.Cpu;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.Socket;

import java.util.List;

final class CpuForm extends PartForm {

    private final ChoiceField<Socket> socket = ChoiceField.one("SOCKET", "Socket", List.of(Socket.values()), Socket::name);
    private final NumberField watts = new NumberField("WATTS", "Power in watts", "120", 1, 1000);
    private final NumberField score = new NumberField("SCORE", "Speed from 1 to 100 (Ryzen 7 7800X3D is 92)", "92", 1, 100);

    @Override
    protected List<FormInput> ownFields() {
        return List.of(socket, watts, score);
    }

    @Override
    protected Part createPart(String id, String name, String shortName, long pricePkr) {
        String spec = socket.value() + " · " + watts.value() + "W";
        return new Cpu(id, name, shortName, spec, pricePkr, socket.value(), watts.value(), score.value());
    }
}
