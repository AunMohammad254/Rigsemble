package com.rigsemble.catalog;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Keeps the processor cool. All coolers have a rating and the sockets they support, but each kind has its own way to
 * tell whether it fits in a case.
 */
public abstract class Cooler extends Part {

    private final int coolingW;
    private final Set<Socket> sockets;

    protected Cooler(String id, String name, String shortName, String spec, long pricePkr, int coolingW, Set<Socket> sockets) {
        super(id, name, shortName, spec, pricePkr);
        this.coolingW = coolingW;
        this.sockets = Set.copyOf(sockets);
    }

    /** The highest processor power, in watts, that the maker says it can cool. */
    public final int coolingW() {
        return coolingW;
    }

    public final Set<Socket> sockets() {
        return sockets;
    }

    /** The sockets as saved, such as "AM5,LGA1700". */
    protected final String socketNames() {
        return sockets.stream().map(Socket::name).sorted().collect(Collectors.joining(","));
    }

    /** The length of its radiator. A cooler without one, as most are, has 0. */
    public int radiatorMm() {
        return 0;
    }

    public abstract boolean fits(Case pcCase);

    /** The size that decides whether it fits, in words. */
    public abstract String sizeText();

    /** The case's limit for this kind of cooler, in words. */
    public abstract String limitText(Case pcCase);

    @Override
    public final Category category() {
        return Category.COOLER;
    }
}
