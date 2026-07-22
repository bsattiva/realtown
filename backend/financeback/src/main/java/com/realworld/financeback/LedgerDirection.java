package com.realworld.financeback;

public enum LedgerDirection {
    DEBIT,
    CREDIT;

    public String databaseValue() {
        return name().toLowerCase();
    }
}
