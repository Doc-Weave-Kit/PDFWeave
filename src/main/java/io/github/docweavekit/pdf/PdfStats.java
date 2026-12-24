package io.github.docweavekit.pdf;

/** Immutable progress sample for a single document. */
public final class PdfStats {
    public final String phase;
    public final int pages, images, vectors;
    public final long components, bytes, elapsedMillis, layoutMillis, paintMillis, writeMillis;
    PdfStats(PdfWeave pdf, String phase) {
        this.phase = phase;
        pages = pdf.pageCount();
        images = pdf.images.size();
        vectors = pdf.vectors.size();
        bytes = pdf.out.size();
        components = pdf.components;
        elapsedMillis = (System.nanoTime()-pdf.started)/1000000;
        layoutMillis = pdf.currentLayoutNanos()/1000000;
        paintMillis = pdf.paintNanos/1000000;
        writeMillis = pdf.writeNanos/1000000;
    }
}
