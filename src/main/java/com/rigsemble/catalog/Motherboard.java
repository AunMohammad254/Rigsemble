package com.rigsemble.catalog;

public final class Motherboard extends Part {

    private final Socket socket;

    public Motherboard(String id, String name, String shortName, String spec, long pricePkr, Socket socket) {
        super(id, name, shortName, spec, pricePkr);
        this.socket = socket;
    }

    public Socket socket() {
        return socket;
    }

    @Override
    public Category category() {
        return Category.MOTHERBOARD;
    }
}
