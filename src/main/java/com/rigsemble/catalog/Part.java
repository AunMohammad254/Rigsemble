package com.rigsemble.catalog;

import java.util.Map;
import java.util.Objects;

/** An immutable PC part. Two parts are equal when their class and id match. */
public abstract class Part {

    private final String id;
    private final String name;
    private final String shortName;
    private final String spec;
    private final long pricePkr;

    protected Part(String id, String name, String shortName, String spec, long pricePkr) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = Objects.requireNonNull(name, "name");
        this.shortName = Objects.requireNonNull(shortName, "shortName");
        this.spec = Objects.requireNonNull(spec, "spec");
        if (pricePkr <= 0) {
            throw new IllegalArgumentException("The price must be above 0");
        }
        this.pricePkr = pricePkr;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String shortName() {
        return shortName;
    }

    public String spec() {
        return spec;
    }

    public long pricePkr() {
        return pricePkr;
    }

    public abstract Category category();

    /** The same part at another price. */
    public abstract Part withPrice(long pricePkr);

    /** What only this type of part has, by the name it is saved under. Each type lists its own. */
    public abstract Map<String, Object> details();

    /** Watts this part adds to the power supply's load. Small parts are covered by the build's fixed allowance. */
    public int powerDrawW() {
        return 0;
    }

    @Override
    public final boolean equals(Object o) {
        return this == o || (o != null && getClass() == o.getClass() && id.equals(((Part) o).id));
    }

    @Override
    public final int hashCode() {
        return Objects.hash(getClass(), id);
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "[" + id + "]";
    }
}
