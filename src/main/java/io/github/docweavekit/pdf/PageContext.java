package io.github.docweavekit.pdf;

/** One-based document and section page numbers, available before body layout. */
public final class PageContext {
    private final int number, section;
    private final double width, height;

    PageContext(int number, int section, Page page) {
        this.number = number;
        this.section = section;
        width = page.width;
        height = page.height;
    }

    public int pageNumber() { return number; }
    public int sectionPageNumber() { return section; }
    public boolean isFirstPage() { return number == 1; }
    public boolean isFirstSectionPage() { return section == 1; }
    public boolean isOdd() { return (number & 1) != 0; }
    public boolean isEven() { return !isOdd(); }
    public double width() { return width; }
    /** Zero for a content-sized page whose final height is still unknown. */
    public double height() { return height; }
    public boolean isAutoHeight() { return height == 0; }
}
