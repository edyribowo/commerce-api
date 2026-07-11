package com.playground.commerce.entity.cart;

/** Lifecycle of a shopping cart. A user has at most one {@link #ACTIVE} cart at a time. */
public enum CartStatus {

    /** Open for edits and eligible for checkout. */
    ACTIVE,

    /** Consumed by a successful checkout; retained for audit but no longer editable. */
    CONVERTED
}
