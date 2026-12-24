package io.github.docweavekit.pdf;

import java.util.function.Function;
import io.github.docweavekit.pdf.Styles.Style;

/** Resolved exactly once before laying out each physical page. */
final class PageFrame {
    final PageContext context;
    final PageStyle.Resolved options;
    final double width, bodyWidth, left, top, bottom, capacity;
    Box header, footer;

    PageFrame(PdfWeave pdf, Page page, Style root, int sectionStart) {
        int number = pdf.pageCount()+1;
        context = new PageContext(number,number-sectionStart,page);
        options = page.resolve(pdf.defaults,context);
        root.containerGap = options.gap;
        double[] margin = options.margin, body = options.body;
        width = page.width - margin[3] - margin[1];
        bodyWidth = width - body[3] - body[1];
        left = margin[3] + body[3];
        if (bodyWidth <= 0) throw invalid("width");
        pdf.atomicLimit = (page.height == 0 ? 14400 : page.height) - margin[0] - margin[2];
        if (pdf.atomicLimit <= 0) throw invalid("height");
        header = measure(pdf,root,options.header);
        footer = measure(pdf,root,options.footer);
        top = margin[0] + body[0] + (header == null ? 0 : header.h + options.headerSpace());
        bottom = margin[2] + body[2] + (footer == null ? 0 : footer.h + options.footerSpace());
        capacity = (page.height == 0 ? 14400 : page.height) - top - bottom;
        if (capacity <= 0) throw invalid("height");
    }

    private IllegalArgumentException invalid(String dimension) {
        return new IllegalArgumentException("No usable body "+dimension+" on page "+context.pageNumber());
    }

    private Box measure(PdfWeave pdf, Style root, Function<PageContext,Component> fn) {
        Component component = fn == null ? null : fn.apply(context);
        if (component == null) return null;
        Box box = component.render().measure(pdf,root,width);
        return box == Box.HIDDEN ? null : box;
    }

    void finish(PdfWeave pdf, Style root, PageStyle last) {
        Function<PageContext,Component> oldHeader = options.header, oldFooter = options.footer;
        last.apply(options,context);
        if (oldHeader != options.header) header = replace(header,measure(pdf,root,options.header),"header");
        if (oldFooter != options.footer) footer = replace(footer,measure(pdf,root,options.footer),"footer");
    }

    private Box replace(Box old, Box value, String name) {
        if (value != null && (old == null || value.h > old.h + .001))
            throw new IllegalArgumentException("lastPage "+name+" exceeds reserved space on page "+context.pageNumber());
        return value;
    }
}
