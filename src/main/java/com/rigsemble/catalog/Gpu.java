package com.rigsemble.catalog;

public final class Gpu extends PoweredPart {

    private final int score;
    private final int lengthMm;
    private final int lengthPx;
    private final int heightPx;
    private final int fans;

    public Gpu(String id, String name, String shortName, String spec, long pricePkr, int tdpW, int score,
               int lengthMm, int lengthPx, int heightPx, int fans) {
        super(id, name, shortName, spec, pricePkr, tdpW);
        this.score = score;
        this.lengthMm = lengthMm;
        this.lengthPx = lengthPx;
        this.heightPx = heightPx;
        this.fans = fans;
    }

    public int score() {
        return score;
    }

    /** The real length, which decides whether it fits in a case. */
    public int lengthMm() {
        return lengthMm;
    }

    /** The length it is drawn at. */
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

    @Override
    public Gpu withPrice(long pricePkr) {
        return new Gpu(id(), name(), shortName(), spec(), pricePkr, tdpW(), score, lengthMm, lengthPx, heightPx, fans);
    }
}
