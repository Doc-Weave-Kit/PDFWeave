package io.github.docweavekit.pdf;

/** Optional starting rules, before section, stripe, column and cell overrides. */
public enum TableLayout {
    GRID, HORIZONTAL, HEADER_ONLY, BOOKTABS;

    private static final PdfStyle LINE=PdfStyle.style().set("border-bottom","0.5 solid #a6b3c1");
    private static final PdfStyle ALL=PdfStyle.style().set("border","0.5 solid #a6b3c1");
    private static final PdfStyle HEAD=LINE.set("border-top","1 solid #334155");
    private static final PdfStyle TOTAL=PdfStyle.style().set("border-top","0.8 solid #334155")
            .set("border-bottom","1 solid #334155");

    PdfStyle rule(String section) {
        if (this==GRID) return ALL;
        if (this==HORIZONTAL) return LINE;
        if (this==HEADER_ONLY) return section.equals("header") ? LINE : null;
        return section.equals("header") ? HEAD : section.equals("footer") ? TOTAL : null;
    }
    public static final class Context {
        public final String section;
        public final long row;
        public final int column,rowSpan,columnSpan;
        Context(String section,long row,int col,Blocks.Cell cell) {
            this.section=section;
            this.row=row;
            column=col;
            rowSpan=cell.rows;
            columnSpan=cell.cols;
        }
    }
}
