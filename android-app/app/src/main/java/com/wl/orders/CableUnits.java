package com.wl.orders;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Cable lengths. 1 guz = 1 yard = 3 feet. The server (add_sale.php) uses the same numbers. */
final class CableUnits {
    static final String[] NAMES = {"meter", "foot", "guz"};

    static double meters(String unit) {
        return "foot".equals(unit) ? 0.3048 : "guz".equals(unit) ? 0.9144 : 1.0;
    }

    static double convert(double amount, String from, String to) {
        return amount * meters(from) / meters(to);
    }

    static String text(double amount) {
        return new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US)).format(amount);
    }

    static String shortName(String unit) {
        return "meter".equals(unit) ? "m" : "foot".equals(unit) ? "ft" : unit;
    }
}
