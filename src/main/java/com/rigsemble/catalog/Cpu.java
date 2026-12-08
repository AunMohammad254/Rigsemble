package com.rigsemble.catalog;

public final class Cpu extends Part {

    private final Socket socket;
    private final int tdpW;
    private final int score;

    public Cpu(String id, String name, String shortName, String spec, long pricePkr, Socket socket, int tdpW, int score) {
        super(id, name, shortName, spec, pricePkr);
        this.socket = socket;
        this.tdpW = tdpW;
        this.score = score;
    }

    public Socket socket() {
        return socket;
    }

    public int tdpW() {
        return tdpW;
    }

    public int score() {
        return score;
    }

    @Override
    public Category category() {
        return Category.CPU;
    }
}
