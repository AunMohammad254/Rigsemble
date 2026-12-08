package com.rigsemble.payment;

/** The answer of a payment attempt. UNAVAILABLE means "no answer": the customer was not charged as far as we know. */
public enum PaymentResult { APPROVED, DECLINED, UNAVAILABLE }
