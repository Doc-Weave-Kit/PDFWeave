package io.github.docweavekit.pdf;

import io.github.docweavekit.pdf.Styles.Style;
import io.github.docweavekit.pdf.Blocks.Cell;

final class CellLayout {
    static Style resolve(Cell cell, PdfWeave pdf, Style parent, boolean header, Padded<?> defaults,
                         PdfStyle common, PdfStyle stripe, PdfStyle column) {
        Style s = pdf.styles.resolve(parent, header ? "th" : "td", cell.classes);
        if (common != null) common.apply(s);
        if (stripe != null) stripe.apply(s);
        if (column != null) column.apply(s);
        if (defaults != null) defaults.applyPadding(s);
        if (cell.inline != null) cell.inline.apply(s);
        cell.applyPadding(s);
        if (cell.bg != null) s.bg = Styles.color(cell.bg);
        for (int i = 0; i < 4; i++)
            if (cell.edges[i] != null) {
                if (!cell.edges[i]) s.edge[i] = null;
                else if (s.edge[i] == null) s.edge[i] = new Styles.Stroke("1 solid #243b53");
                else {
                    s.edge[i].visible = true;
                    if (s.edge[i].width == 0) s.edge[i].width = 1;
                }
            }
        return s;
    }
}
