package io.github.docweavekit.pdf;

import java.util.Objects;
import java.util.function.*;
import static io.github.docweavekit.pdf.Blocks.*;

/** Shared fluent options. Page updates itself, while PageStyle returns a new value. */
public abstract class PageOptions<S extends PageOptions<S>> {
    PageOptions() {}
    abstract S change(Consumer<PageStyle.Resolved> patch, boolean geometry);
    abstract S rule(Predicate<PageContext> test, PageStyle patch);

    public S margin(double all) { return margin(all, all); }
    public S margin(double vertical, double horizontal) {
        return margin(vertical, horizontal, vertical, horizontal);
    }
    public S margin(double top, double right, double bottom, double left) {
        double[] values = {nonnegative(top),nonnegative(right),nonnegative(bottom),nonnegative(left)};
        return change(p -> System.arraycopy(values,0,p.margin,0,4), true);
    }
    public S margin(String all) { return margin(points(all)); }
    public S margin(String vertical, String horizontal) {
        return margin(points(vertical),points(horizontal));
    }
    public S margin(String top, String right, String bottom, String left) {
        return margin(points(top),points(right),points(bottom),points(left));
    }
    public S marginTop(double value) {
        nonnegative(value);
        return change(p -> p.margin[0] = value, true);
    }
    public S marginTop(String value) { return marginTop(points(value)); }
    public S marginRight(double value) {
        nonnegative(value);
        return change(p -> p.margin[1] = value, true);
    }
    public S marginRight(String value) { return marginRight(points(value)); }
    public S marginBottom(double value) {
        nonnegative(value);
        return change(p -> p.margin[2] = value, true);
    }
    public S marginBottom(String value) { return marginBottom(points(value)); }
    public S marginLeft(double value) {
        nonnegative(value);
        return change(p -> p.margin[3] = value, true);
    }
    public S marginLeft(String value) { return marginLeft(points(value)); }

    public S bodyPadding(double all) { return bodyPadding(all, all); }
    public S bodyPadding(double vertical, double horizontal) {
        return bodyPadding(vertical, horizontal, vertical, horizontal);
    }
    public S bodyPadding(double top, double right, double bottom, double left) {
        double[] values = {nonnegative(top),nonnegative(right),nonnegative(bottom),nonnegative(left)};
        return change(p -> System.arraycopy(values,0,p.body,0,4), true);
    }
    public S bodyPadding(String all) { return bodyPadding(points(all)); }
    public S bodyPadding(String vertical, String horizontal) {
        return bodyPadding(points(vertical),points(horizontal));
    }
    public S bodyPadding(String top, String right, String bottom, String left) {
        return bodyPadding(points(top),points(right),points(bottom),points(left));
    }
    public S bodyPaddingTop(double value) {
        nonnegative(value);
        return change(p -> p.body[0] = value, true);
    }
    public S bodyPaddingTop(String value) { return bodyPaddingTop(points(value)); }
    public S bodyPaddingRight(double value) {
        nonnegative(value);
        return change(p -> p.body[1] = value, true);
    }
    public S bodyPaddingRight(String value) { return bodyPaddingRight(points(value)); }
    public S bodyPaddingBottom(double value) {
        nonnegative(value);
        return change(p -> p.body[2] = value, true);
    }
    public S bodyPaddingBottom(String value) { return bodyPaddingBottom(points(value)); }
    public S bodyPaddingLeft(double value) {
        nonnegative(value);
        return change(p -> p.body[3] = value, true);
    }
    public S bodyPaddingLeft(String value) { return bodyPaddingLeft(points(value)); }

    public S gap(double value) {
        nonnegative(value);
        return change(p -> p.gap = value, true);
    }
    public S gap(String value) { return gap(points(value)); }
    public S headerGap(double value) {
        nonnegative(value);
        return change(p -> p.headerGap = value, true);
    }
    public S headerGap(String value) { return headerGap(points(value)); }
    public S footerGap(double value) {
        nonnegative(value);
        return change(p -> p.footerGap = value, true);
    }
    public S footerGap(String value) { return footerGap(points(value)); }

    public S header(IntFunction<Component> fn) {
        return fn == null ? noHeader() : headerContext(c -> fn.apply(c.pageNumber()));
    }

    public S footer(IntFunction<Component> fn) {
        return fn == null ? noFooter() : footerContext(c -> fn.apply(c.pageNumber()));
    }

    public S headerContext(Function<PageContext,Component> fn) {
        Objects.requireNonNull(fn);
        return change(p -> p.header = fn, false);
    }

    public S footerContext(Function<PageContext,Component> fn) {
        Objects.requireNonNull(fn);
        return change(p -> p.footer = fn, false);
    }

    public S noHeader() { return change(p -> p.header = null, false); }
    public S noFooter() { return change(p -> p.footer = null, false); }
    public S noHeaderFooter() { return change(p -> p.header = p.footer = null, false); }

    /** Remove page furniture, outside margins, body padding and body gaps. */
    public S fullBleed() {
        return change(p -> {
            p.header = p.footer = null;
            java.util.Arrays.fill(p.margin,0);
            java.util.Arrays.fill(p.body,0);
            p.gap = 0;
            p.headerGap = p.footerGap = Double.NaN;
        }, true);
    }

    public S onPage(int number, UnaryOperator<PageStyle> configure) {
        if (number < 1) throw new IllegalArgumentException("Page numbers start at 1");
        return onPage(n -> n == number,configure);
    }

    public S onPage(IntPredicate test, UnaryOperator<PageStyle> configure) {
        Objects.requireNonNull(test);
        return onPageContext(c -> test.test(c.pageNumber()),configure);
    }

    public S onPageContext(Predicate<PageContext> test, UnaryOperator<PageStyle> configure) {
        return rule(Objects.requireNonNull(test),PageStyle.patch(configure));
    }

    public S firstPage(UnaryOperator<PageStyle> configure) {
        return onPageContext(PageContext::isFirstPage,configure);
    }
    public S firstSectionPage(UnaryOperator<PageStyle> configure) {
        return onPageContext(PageContext::isFirstSectionPage,configure);
    }
    public S oddPages(UnaryOperator<PageStyle> configure) {
        return onPageContext(PageContext::isOdd,configure);
    }
    public S evenPages(UnaryOperator<PageStyle> configure) {
        return onPageContext(PageContext::isEven,configure);
    }
}
