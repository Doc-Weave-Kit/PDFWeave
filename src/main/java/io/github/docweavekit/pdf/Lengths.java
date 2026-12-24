package io.github.docweavekit.pdf;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Absolute lengths at 72 points or 96 CSS pixels per inch. */
final class Lengths {
    private Lengths() {}
    private static final Pattern LENGTH = Pattern.compile(
        "((?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?)\\s*(pt|px|mm|cm|in|pc)?");

    static double points(String value) {
        Matcher m = LENGTH.matcher(value.trim().toLowerCase(Locale.ROOT));
        if (!m.matches()) throw new IllegalArgumentException("Invalid length: " + value);
        double n = Double.parseDouble(m.group(1));
        String unit = m.group(2);
        if ("px".equals(unit)) n *= 0.75;
        else if ("mm".equals(unit)) n = n / 25.4 * 72;
        else if ("cm".equals(unit)) n = n / 2.54 * 72;
        else if ("in".equals(unit)) n *= 72;
        else if ("pc".equals(unit)) n *= 12;
        if (!Double.isFinite(n)) throw new IllegalArgumentException("Invalid length: " + value);
        return n;
    }
}
