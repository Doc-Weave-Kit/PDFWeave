package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import io.github.docweavekit.pdf.Styles.Style;
import java.util.Objects;

/** Register a destination only when its final page is painted. */
public final class Heading extends Block<Heading> {
    final int level;
    final String key,title;
    private final boolean visible;
    boolean outline=true;
    Heading(int level,String key,String title,boolean visible) {
        super(visible ? "heading" : "bookmark");
        if (level<1 || level>32 || key.isEmpty() || key.startsWith("@"))
            throw new IllegalArgumentException("Invalid heading level or anchor");
        this.level=level;
        this.key=key;
        this.title=Objects.requireNonNull(title);
        this.visible=visible;
        if (visible) style(PdfStyle.style().bold().fontSize(Math.max(12,22-3*level)));
        else keep=true;
    }
    public Heading bookmark(boolean enabled) { outline=enabled; return this; }
    @Override Box content(PdfWeave pdf,Style style,double width) {
        Box body=visible ? text(title).measure(pdf,style,width) : Box.HIDDEN;
        return new Box(body.h,body.baseline,(c,x,y)->{
            c.pdf.navigation.record(this,c.destinationY(x,y));
            body.draw(c,x,y);
        });
    }
}
