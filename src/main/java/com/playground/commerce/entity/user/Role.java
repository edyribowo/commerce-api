package com.playground.commerce.entity.user;

/** Authorisation roles. Kept deliberately coarse — the point is to exercise 403 paths, not to model RBAC. */
public enum Role {

    /** Can shop: cart, checkout, payment, and their own orders. */
    USER,

    /** Everything a USER can do, plus mutating the product catalogue. */
    ADMIN;

    /** ADMIN satisfies any role requirement; USER satisfies only USER. */
    public boolean satisfies(Role required) {
        return this == ADMIN || this == required;
    }
}
