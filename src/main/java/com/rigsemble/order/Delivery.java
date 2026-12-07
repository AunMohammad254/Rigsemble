package com.rigsemble.order;

/** How an order reaches the customer. */
public enum Delivery {
    STANDARD(0, "Standard", "3–5 days, nationwide"),
    EXPRESS(1500, "Express", "Next day · LHE / KHI / ISB"),
    PICKUP(0, "Store pickup", "Hafeez Centre, Lahore");

    private final long feePkr;
    private final String label;
    private final String note;

    Delivery(long feePkr, String label, String note) {
        this.feePkr = feePkr;
        this.label = label;
        this.note = note;
    }

    public long feePkr() {
        return feePkr;
    }

    public String label() {
        return label;
    }

    public String note() {
        return note;
    }
}
