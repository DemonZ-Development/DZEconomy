package org.demonz.dev.dzeconomy.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyUtil {

    public static final int DEFAULT_SCALE = 2;

    public static final RoundingMode ROUNDING_MODE = RoundingMode.HALF_UP;

    private MoneyUtil() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static double round(double value, int scale) {
        if (!Double.isFinite(value)) {
            return value;
        }
        return BigDecimal.valueOf(value).setScale(scale, ROUNDING_MODE).doubleValue();
    }

    public static double round(double value) {
        return round(value, DEFAULT_SCALE);
    }

    public static double add(double a, double b, int scale) {
        if (!Double.isFinite(a) || !Double.isFinite(b)) {
            return a + b;
        }
        return BigDecimal.valueOf(a)
                .add(BigDecimal.valueOf(b))
                .setScale(scale, ROUNDING_MODE)
                .doubleValue();
    }

    public static double add(double a, double b) {
        return add(a, b, DEFAULT_SCALE);
    }

    public static double subtract(double a, double b, int scale) {
        if (!Double.isFinite(a) || !Double.isFinite(b)) {
            return a - b;
        }
        return BigDecimal.valueOf(a)
                .subtract(BigDecimal.valueOf(b))
                .setScale(scale, ROUNDING_MODE)
                .doubleValue();
    }

    public static double subtract(double a, double b) {
        return subtract(a, b, DEFAULT_SCALE);
    }

    public static double multiply(double a, double b, int scale) {
        if (!Double.isFinite(a) || !Double.isFinite(b)) {
            return a * b;
        }
        return BigDecimal.valueOf(a)
                .multiply(BigDecimal.valueOf(b))
                .setScale(scale, ROUNDING_MODE)
                .doubleValue();
    }

    public static double multiply(double a, double b) {
        return multiply(a, b, DEFAULT_SCALE);
    }

    public static int compare(double a, double b) {
        return compare(a, b, DEFAULT_SCALE);
    }

    public static int compare(double a, double b, int scale) {
        if (!Double.isFinite(a) || !Double.isFinite(b)) {
            return Double.compare(a, b);
        }
        return Double.compare(round(a, scale), round(b, scale));
    }

    /**
     * Formats a currency amount with grouping and exactly {@code scale}
     * fraction digits (e.g. scale 0 renders {@code 1,235}, scale 2 renders
     * {@code 1,234.56}). Non-finite values are rendered as-is.
     */
    public static String formatAmount(double value, int scale) {
        if (!Double.isFinite(value)) {
            return String.valueOf(value);
        }
        int safeScale = Math.max(0, scale);
        StringBuilder pattern = new StringBuilder("#,##0");
        if (safeScale > 0) {
            pattern.append('.');
            for (int i = 0; i < safeScale; i++) {
                pattern.append('0');
            }
        }
        java.text.DecimalFormatSymbols symbols = java.text.DecimalFormatSymbols.getInstance(java.util.Locale.US);
        return new java.text.DecimalFormat(pattern.toString(), symbols).format(round(value, safeScale));
    }
}
