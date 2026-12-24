package io.github.docweavekit.pdf;

import java.util.*;
import java.util.function.*;

/** Immutable, sparse page settings. Callbacks should be safe for reuse. */
public final class PageStyle extends PageOptions<PageStyle> {
    static final class Resolved {
        final double[] margin = {32,32,32,32};
        final double[] body = new double[4];
        double gap = 8, headerGap = Double.NaN, footerGap = Double.NaN;
        Function<PageContext,Component> header, footer;

        double headerSpace() { return Double.isNaN(headerGap) ? gap : headerGap; }
        double footerSpace() { return Double.isNaN(footerGap) ? gap : footerGap; }
    }

    private static final class Rule {
        final Predicate<PageContext> test;
        final PageStyle patch;
        Rule(Predicate<PageContext> test, PageStyle patch) {
            this.test = test;
            this.patch = patch;
        }
    }

    private final List<Consumer<Resolved>> settings;
    private final List<Rule> rules;
    final boolean geometry;

    private PageStyle(List<Consumer<Resolved>> settings, List<Rule> rules, boolean geometry) {
        this.settings = settings;
        this.rules = rules;
        this.geometry = geometry;
    }

    public static PageStyle pageStyle() {
        return new PageStyle(Collections.emptyList(), Collections.emptyList(), false);
    }

    @Override PageStyle change(Consumer<Resolved> patch, boolean layout) {
        List<Consumer<Resolved>> copy = new ArrayList<>(settings);
        copy.add(patch);
        return new PageStyle(copy,rules,geometry || layout);
    }

    @Override PageStyle rule(Predicate<PageContext> test, PageStyle patch) {
        List<Rule> copy = new ArrayList<>(rules);
        copy.add(new Rule(test,patch));
        return new PageStyle(settings,copy,geometry);
    }

    static PageStyle patch(UnaryOperator<PageStyle> configure) {
        PageStyle patch = Objects.requireNonNull(configure.apply(pageStyle()));
        if (!patch.rules.isEmpty()) throw new IllegalArgumentException("Do not nest page rules");
        return patch;
    }

    boolean variable() {
        for (Rule rule : rules) if (rule.patch.geometry) return true;
        return false;
    }

    void apply(Resolved result,PageContext context) {
        for (Consumer<Resolved> setting : settings) setting.accept(result);
        for (Rule rule : rules) if (rule.test.test(context)) rule.patch.apply(result,context);
    }
}
