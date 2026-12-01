package com.bidglass.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CurrencyFormatterTest {

    @Test
    void formatsIndianNumberGroupingDeterministically() {
        assertEquals("0.00", CurrencyFormatter.formatIndianNumber(null));
        assertEquals("50.00", CurrencyFormatter.formatIndianNumber(new BigDecimal("50")));
        assertEquals("999.50", CurrencyFormatter.formatIndianNumber(new BigDecimal("999.5")));
        assertEquals("5,000.00", CurrencyFormatter.formatIndianNumber(new BigDecimal("5000.00")));
        assertEquals("25,000.00", CurrencyFormatter.formatIndianNumber(new BigDecimal("25000")));
        assertEquals("1,25,000.00", CurrencyFormatter.formatIndianNumber(new BigDecimal("125000.00")));
        assertEquals("50,00,00,000.00", CurrencyFormatter.formatIndianNumber(new BigDecimal("500000000.00")));
        assertEquals("-1,234.57", CurrencyFormatter.formatIndianNumber(new BigDecimal("-1234.567")));
        assertEquals("₹1,25,000.00", CurrencyFormatter.formatInr(new BigDecimal("125000")));
    }
}
