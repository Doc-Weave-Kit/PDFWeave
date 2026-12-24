package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import java.util.*;
import java.util.function.*;

/** One logical section, possibly producing several physical pages. */
public final class Page extends PageOptions<Page> {
    final double width, height;
    private PageStyle style = PageStyle.pageStyle();
    private PageStyle inline = PageStyle.pageStyle();
    PageStyle last;
    final List<Component> body = new ArrayList<>();
    final List<Overlay> overlays = new ArrayList<>();
    String anchor, classes = "";
    Picture cover;
    Fit coverFit;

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

    public Page style(PageStyle value) {
        style = Objects.requireNonNull(value);
        return this;
    }

    @Override Page change(Consumer<PageStyle.Resolved> patch,boolean geometry) {
        inline = inline.change(patch,geometry);
        return this;
    }

    @Override Page rule(Predicate<PageContext> test,PageStyle patch) {
        inline = inline.rule(test,patch);
        return this;
    }

    /** Replace or hide furniture in the reserved space on the final page of this section. */
    public Page lastPage(UnaryOperator<PageStyle> configure) {
        PageStyle patch = PageStyle.patch(configure);
        if (patch.geometry) throw new IllegalArgumentException("lastPage only accepts headers and footers");
        last = patch;
        return this;
    }

    boolean variable(PageStyle defaults) {
        return defaults.variable() || style.variable() || inline.variable();
    }

    PageStyle.Resolved resolve(PageStyle defaults, PageContext context) {
        PageStyle.Resolved settings = new PageStyle.Resolved();
        defaults.apply(settings,context);
        style.apply(settings,context);
        inline.apply(settings,context);
        return settings;
    }

    // Retain the original method descriptors for clients compiled against earlier versions.
    @Override public Page margin(double value) { return super.margin(value); }
    @Override public Page gap(double value) { return super.gap(value); }
    @Override public Page header(IntFunction<Component> fn) { return super.header(fn); }
    @Override public Page footer(IntFunction<Component> fn) { return super.footer(fn); }

    public Page anchor(String name) {
        anchor = Objects.requireNonNull(name);
        return this;
    }

    public Page role(String classes) {
        this.classes = classes;
        return this;
    }

    public Page cover(Picture image) {
        coverFit = null;
        cover = image;
        return this;
    }

    public Page cover(Picture image, Fit fit) {
        cover = Objects.requireNonNull(image);
        coverFit = Objects.requireNonNull(fit);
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
