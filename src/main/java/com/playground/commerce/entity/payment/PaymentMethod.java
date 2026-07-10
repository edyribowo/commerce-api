package com.playground.commerce.entity.payment;

/** Supported tender types. Only {@link #CREDIT_CARD} requires card details. */
public enum PaymentMethod {

    CREDIT_CARD,
    BANK_TRANSFER,
    WALLET;

    public boolean requiresCardDetails() {
        return this == CREDIT_CARD;
    }
}
