package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import java.util.*;
import java.util.function.IntFunction;

/** One logical section, possibly producing several physical pages. */
public final class Page {
    final double width, height;
    double margin = 32, gap = 8;
    final List<Component> body = new ArrayList<>();
    final List<Overlay> overlays = new ArrayList<>();
    IntFunction<Component> header, footer;
    String anchor, classes = "";
    Picture cover;

    private Page(double w, double h) {
        width = positive(w);
        height = h;
    }

    public static Page fixed(String width, String height) {
        return fixed(points(width),points(height));
    }

    public static Page auto(String width) { return auto(points(width)); }

    public static Page fixed(double w, double h) {
        return new Page(w, positive(h));
    }

    public static Page auto(double w) {
        return new Page(w, 0);
    }

    public static Page a4() {
        return fixed(595.28, 841.89);
    }

    public Page margin(double value) {
        margin = nonnegative(value);
        return this;
    }

    public Page gap(double value) {
        gap = nonnegative(value);
        return this;
    }

    public Page anchor(String name) {
        anchor = Objects.requireNonNull(name);
        return this;
    }

    public Page role(String classes) {
        this.classes = classes;
        return this;
    }

    public Page header(IntFunction<Component> fn) {
        header = fn;
        return this;
    }

    public Page footer(IntFunction<Component> fn) {
        footer = fn;
        return this;
    }

    public Page cover(Picture image) {
        cover = image;
        return this;
    }

    public Page at(double x, double y, double width, Component component) {
        overlays.add(new Overlay(nonnegative(x), nonnegative(y), positive(width), component));
        return this;
    }

    public Page add(Component... components) {
        Collections.addAll(body, components);
        return this;
    }

    static final class Overlay {
        final double x, y, width;
        final Component component;

        Overlay(double x, double y, double width, Component component) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.component = component;
        }
    }
}
