package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import java.awt.Color;
import java.util.*;
import java.util.function.Consumer;

/** A partial connector style. Unspecified settings inherit from the tree or parent. */
public final class Connector {
    public enum Arrow {
        NONE,
        TRIANGLE,
        HOLLOW_TRIANGLE,
        OPEN,
        DIAMOND,
        HOLLOW_DIAMOND,
        CIRCLE,
        BAR
    }

    enum Route {
        ORTHOGONAL,
        STRAIGHT,
        CURVE,
        NONE
    }

    Route route;
    Color color;
    Double width, radius;
    double[] dash;
    final Tip start = new Tip(), end = new Tip();

    Connector() {}

    static Connector defaults() {
        return new Connector().orthogonal().color("#64748B").width(1).radius(0).noArrow();
    }

    Connector overlay(Connector other) {
        if (other == null) return this;
        if (other.route != null) route = other.route;
        if (other.color != null) color = other.color;
        if (other.width != null) width = other.width;
        if (other.radius != null) radius = other.radius;
        if (other.dash != null) dash = other.dash;
        start.overlay(other.start);
        end.overlay(other.end);
        return this;
    }

    public Connector orthogonal() {
        route = Route.ORTHOGONAL;
        return this;
    }

    public Connector straight() {
        route = Route.STRAIGHT;
        return this;
    }

    public Connector curve() {
        route = Route.CURVE;
        return this;
    }

    public Connector none() {
        route = Route.NONE;
        return this;
    }

    public Connector width(double points) {
        width = positive(points);
        return this;
    }

    public Connector color(String value) {
        color = Objects.requireNonNull(Styles.color(value));
        return this;
    }

    public Connector radius(double points) {
        radius = nonnegative(points);
        return this;
    }

    public Connector dashed(double on, double off) {
        dash = new double[] {positive(on), positive(off)};
        return this;
    }

    public Connector solid() {
        dash = new double[0];
        return this;
    }

    public Connector arrow(Arrow type) {
        return endArrow(type);
    }

    public Connector noArrow() {
        return startArrow(Arrow.NONE).endArrow(Arrow.NONE);
    }

    public Connector arrowSize(double points) {
        start.size(points);
        end.size(points);
        return this;
    }

    public Connector startArrow(Arrow type) {
        start.type(type);
        return this;
    }

    public Connector endArrow(Arrow type) {
        end.type(type);
        return this;
    }

    public Connector startArrow(Consumer<Tip> configure) {
        configure.accept(start);
        return this;
    }

    public Connector endArrow(Consumer<Tip> configure) {
        configure.accept(end);
        return this;
    }

    public static final class Tip {
        Arrow type;
        Double length, width, gap;
        Color color;

        Tip() {}

        void overlay(Tip other) {
            if (other.type != null) type = other.type;
            if (other.width != null) width = other.width;
            if (other.length != null) length = other.length;
            if (other.gap != null) gap = other.gap;
            if (other.color != null) color = other.color;
        }

        public Tip type(Arrow type) {
            this.type = Objects.requireNonNull(type);
            return this;
        }

        public Tip size(double points) {
            return length(points).width(points);
        }

        public Tip length(double points) {
            length = positive(points);
            return this;
        }

        public Tip width(double points) {
            width = positive(points);
            return this;
        }

        public Tip gap(double points) {
            gap = nonnegative(points);
            return this;
        }

        public Tip color(String value) {
            color = Objects.requireNonNull(Styles.color(value));
            return this;
        }

        double extent(double stroke) {
            return type == Arrow.NONE ? 0 : length != null ? length : Math.max(6, stroke * 4);
        }

        double breadth(double stroke) {
            return type == Arrow.NONE ? 0 : width != null ? width : extent(stroke);
        }

        double clearance() {
            return type == Arrow.NONE ? 0 : gap == null ? 2 : gap;
        }

        double reserve(double stroke) {
            return clearance() + extent(stroke);
        }
    }

    void property(String key, String value) {
        String enumValue = value.toUpperCase(Locale.ROOT).replace('-', '_');
        switch (key) {
            case "line-type":
                route = Route.valueOf(enumValue);
                break;
            case "stroke":
                color(value);
                break;
            case "stroke-width":
                width(Styles.length(value));
                break;
            case "stroke-radius":
                radius(Styles.length(value));
                break;
            case "stroke-dasharray":
                if (value.equals("none")) solid();
                else {
                    String[] parts = value.split("[,\\s]+");
                    if (parts.length != 2)
                        throw new IllegalArgumentException("Expected on and off lengths");
                    dashed(Styles.length(parts[0]), Styles.length(parts[1]));
                }
                break;
            case "arrow-start":
                startArrow(Arrow.valueOf(enumValue));
                break;
            case "arrow-end":
                endArrow(Arrow.valueOf(enumValue));
                break;
            case "arrow-size":
                arrowSize(Styles.length(value));
                break;
            case "arrow-length":
                start.length(Styles.length(value));
                end.length(Styles.length(value));
                break;
            case "arrow-width":
                start.width(Styles.length(value));
                end.width(Styles.length(value));
                break;
            case "arrow-color":
                start.color(value);
                end.color(value);
                break;
            case "arrow-gap":
                start.gap(Styles.length(value));
                end.gap(Styles.length(value));
                break;
            default:
                break;
        }
    }
}
