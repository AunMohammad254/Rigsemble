package com.rigsemble.catalog;

public final class Gpu extends Part {

    private final int tdpW;
    private final int score;
    private final int lengthPx;
    private final int heightPx;
    private final int fans;

    public Gpu(String id, String name, String shortName, String spec, long pricePkr, int tdpW, int score, int lengthPx, int heightPx, int fans) {
        super(id, name, shortName, spec, pricePkr);
        this.tdpW = tdpW;
        this.score = score;
        this.lengthPx = lengthPx;
        this.heightPx = heightPx;
        this.fans = fans;
    }

    public int tdpW() {
        return tdpW;
    }

    public int score() {
        return score;
    }

    public int lengthPx() {
        return lengthPx;
    }

    public int heightPx() {
        return heightPx;
    }

    public int fans() {
        return fans;
    }

    @Override
    public Category category() {
        return Category.GPU;
    }
}
