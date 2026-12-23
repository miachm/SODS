package com.github.miachm.sods;

import java.text.NumberFormat;
import java.util.Currency;
import java.util.Objects;

/**
 * This class represents a Currency in a Spreadsheet
 *
 * It contains the current currency object (java.util.Currency) and the numeric value
 */

public class OfficeCurrency {
    private final Currency currency;
    private final String currencyCode; // kept even if java.util.Currency does not know it
    private final Double value;
    private final NumberFormat format;

    /**
     * It builds an inmutable class of the OfficeCurrency
     *
     * @param currency The currency instance class, it specify which currency is. It can be null
     * @param value The numeric value. It can be null.
     */

    public OfficeCurrency(Currency currency, Double value)
    {
        this(currency, value, NumberFormat.getCurrencyInstance());
    }


    /**
     * It builds an inmutable class of the OfficeCurrency
     *
     * @param currency The currency instance class, it specify which currency is. It can be null
     * @param value The numeric value. It can be null.
     * @param format How the currency value should be formatted in a string
     */
    public OfficeCurrency(Currency currency, Double value, NumberFormat format)
    {
        this(currency, currency != null ? currency.getCurrencyCode() : null, value, format);
    }

    private OfficeCurrency(Currency currency, String currencyCode, Double value, NumberFormat format)
    {
        this.currency = currency;
        this.currencyCode = currencyCode;
        this.value = value;
        this.format = format;
        if (currency != null)
            this.format.setCurrency(currency);
    }

    /** Creates a currency from the code in a file; a code Java does not know gives a null currency but is kept. */
    static OfficeCurrency ofCode(String code, Double value) {
        if (code == null || code.isEmpty()) {
            return new OfficeCurrency(null, value);
        }
        Currency currency = null;
        try {
            currency = Currency.getInstance(code);
        } catch (IllegalArgumentException e) {
            // not an ISO 4217 code, e.g. BTC
        }
        return new OfficeCurrency(currency, code, value, NumberFormat.getCurrencyInstance());
    }

    /**
     * Returns the currency.
     *
     * @return The currency, or null if there is none or the file uses a code unknown to {@link Currency}
     */
    public Currency getCurrency() {
        return currency;
    }

    String getCurrencyCode() {
        return currencyCode;
    }

    public Double getValue() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        OfficeCurrency that = (OfficeCurrency) o;

        if (!Objects.equals(currencyCode, that.currencyCode)) return false;
        return value != null ? value.equals(that.value) : that.value == null;
    }

    @Override
    public int hashCode() {
        int result = currencyCode != null ? currencyCode.hashCode() : 0;
        result = 31 * result + (value != null ? value.hashCode() : 0);
        return result;
    }

    /** It prints the money quantity in a standard form (value + currency name)
     *
     * For example:
     * 5EUR
     * 10USD
     * or "" when there is no value
     */

    @Override
    public String toString() {
        if (value == null) {
            return "";
        }
        if (currency == null && currencyCode != null) {
            return value + " " + currencyCode; // the format would show the default locale's currency
        }
        return "" + format.format(value);
    }
}
