package com.foodnova.domain;

/** How the order entered the system. All three share one scheduler and one sequence. */
public enum Channel {
    STUDENT(""), GUEST("G"), WALKIN("W");

    private final String tokenSuffix;

    Channel(String tokenSuffix) { this.tokenSuffix = tokenSuffix; }

    /** A-047 (student), AG-049 (guest), AW-048 (walk-in). */
    public String token(String canteenCode, int seq) {
        return String.format("%s%s-%03d", canteenCode, tokenSuffix, seq);
    }
}
