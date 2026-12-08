package com.rigsemble.catalog;

public final class Cpu extends PoweredPart {

    private final Socket socket;
    private final int score;

    public Cpu(String id, String name, String shortName, String spec, long pricePkr, Socket socket, int tdpW, int score) {
        super(id, name, shortName, spec, pricePkr, tdpW);
        this.socket = socket;
        this.score = score;
    }

    public Socket socket() {
        return socket;
    }

    public int score() {
        return score;
    }

    @Override
    public Category category() {
        return Category.CPU;
    }

    @Override
    public Cpu withPrice(long pricePkr) {
        return new Cpu(id(), name(), shortName(), spec(), pricePkr, socket, tdpW(), score);
    }
}
