package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import io.github.docweavekit.pdf.Styles.Style;
import java.util.*;

/** Templates are repeatable atomic components. The body is never replayed. */
final class Bands {
    Component first, next, footer;
    Box top, bottom;
    int fragment;
    double width;
    Bands copy() {
        Bands b=new Bands();
        b.first=first;
        b.next=next;
        b.footer=footer;
        return b;
    }
    void measure(PdfWeave pdf,Style style,double w,int number) {
        if (fragment==number && width==w) return;
        fragment=number;
        width=w;
        Component header=number==1 ? first : next;
        top=header==null ? Box.HIDDEN : pdf.render(header).measure(pdf,style,w);
        bottom=footer==null ? Box.HIDDEN : pdf.render(footer).measure(pdf,style,w);
    }
    double height() { return (top==null ? 0 : top.h)+(bottom==null ? 0 : bottom.h); }
    Box surround(Box body) {
        return body==Box.HIDDEN ? body : Box.stack(Arrays.asList(top,body,bottom),0);
    }
}
