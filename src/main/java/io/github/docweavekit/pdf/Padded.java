package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import io.github.docweavekit.pdf.Styles.Style;

/** Inline insets. Unspecified sides keep their stylesheet values. */
public abstract class Padded<T extends Padded<T>> {
    private double[] insets;

    Padded() {}

    @SuppressWarnings("unchecked")
    private T set(int side, double value) {
        if (insets == null) insets = new double[] {-1, -1, -1, -1};
        insets[side] = nonnegative(value);
        return (T) this;
    }

    public final T padding(double all) {
        return padding(all, all, all, all);
    }

    public final T padding(double vertical, double horizontal) {
        return padding(vertical, horizontal, vertical, horizontal);
    }

    public final T padding(double top, double right, double bottom, double left) {
        paddingTop(top);
        paddingRight(right);
        paddingBottom(bottom);
        return paddingLeft(left);
    }

    public final T paddingTop(double v) {
        return set(0, v);
    }

    public final T paddingRight(double v) {
        return set(1, v);
    }

    public final T paddingBottom(double v) {
        return set(2, v);
    }

    public final T paddingLeft(double v) {
        return set(3, v);
    }

    final boolean hasPadding() { return insets != null; }

    final void applyPadding(Style s) {
        if (insets != null) for (int i = 0; i < 4; i++) if (insets[i] >= 0) s.pad[i] = insets[i];
    }

    final void copyPadding(Padded<?> other) {
        if (insets != null) other.insets = insets.clone();
    }
}
