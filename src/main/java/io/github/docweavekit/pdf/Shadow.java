package io.github.docweavekit.pdf;

import java.awt.Color;
import java.util.Objects;
import java.util.function.Consumer;
import static io.github.docweavekit.pdf.Blocks.*;

/** Immutable panel shadow. All lengths are in points. */
public final class Shadow {
    public static final Shadow SMALL=new Builder().offset(1,2).blur(4).build();
    public static final Shadow MEDIUM=new Builder().build();
    public static final Shadow LARGE=new Builder().offset(5,8).blur(16).build();

    final ShadowMode mode;
    final Color color;
    final double dx,dy,blur,spread,alpha;
    final int dpi;

    private Shadow(Builder b) {
        mode=b.mode; color=b.color; dx=b.dx; dy=b.dy;
        blur=b.blur; spread=b.spread; alpha=b.alpha; dpi=b.dpi;
    }
    public static Shadow of(Consumer<Builder> configure) {
        Builder b=new Builder();
        configure.accept(b);
        return b.build();
    }
    public static final class Builder {
        private ShadowMode mode=ShadowMode.VECTOR;
        private Color color=Color.BLACK;
        private double dx=3,dy=4,blur=8,spread,alpha=.16;
        private int dpi=144;
        public Builder mode(ShadowMode v) { mode=Objects.requireNonNull(v); return this; }
        public Builder color(String v) { color=Objects.requireNonNull(Styles.color(v)); return this; }
        private double range(double v,double max) {
            if (Math.abs(finite(v))>max) throw new IllegalArgumentException("Shadow parameter out of range");
            return v;
        }
        public Builder offset(double x,double y) { return offsetX(x).offsetY(y); }
        public Builder offsetX(double v) { dx=range(v,14400); return this; }
        public Builder offsetY(double v) { dy=range(v,14400); return this; }
        public Builder spread(double v) { spread=range(v,14400); return this; }
        public Builder blur(double v) { blur=range(nonnegative(v),512); return this; }
        public Builder opacity(double v) { alpha=range(nonnegative(v),1); return this; }
        public Builder dpi(int v) {
            if (v<36 || v>600) throw new IllegalArgumentException("Shadow DPI must be 36..600");
            dpi=v;
            return this;
        }
        public Shadow build() { return new Shadow(this); }
    }
}
