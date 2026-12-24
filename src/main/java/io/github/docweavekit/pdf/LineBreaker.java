package io.github.docweavekit.pdf;

import java.util.List;
import io.github.docweavekit.pdf.TextLayout.Letter;

/** Work on code points across style boundaries. Null is a forced line break. */
final class LineBreaker {
    private static final String OPEN = "（《【〈「『〔［“‘([{";
    private static final String CLOSE = "，。！？：；、）》】〉」』〕］”’…,.!?;:)]}";
    static boolean cjk(int cp) {
        Character.UnicodeScript s = Character.UnicodeScript.of(cp);
        return s==Character.UnicodeScript.HAN || s==Character.UnicodeScript.HIRAGANA
                || s==Character.UnicodeScript.KATAKANA || s==Character.UnicodeScript.HANGUL;
    }
    private static boolean boundary(int left,int right) {
        if (OPEN.indexOf(left)>=0 || CLOSE.indexOf(right)>=0) return false;
        return left==' ' || left=='-' || left>=0x2e80 || right>=0x2e80;
    }
    static int end(List<Letter> items,int from,double area,boolean wrap,boolean truncate) {
        double w = 0;
        int last = from;
        for (int i=from;i<items.size();i++) {
            Letter a = items.get(i);
            if (a==null) return i;
            if (i>from) {
                Letter previous = items.get(i-1);
                if (a.breakBefore || boundary(previous.cp(),a.cp())) last=i;
                w+=previous.style.letter;
            }
            w+=a.advance;
            if (w>area+.001) {
                if (!wrap && !truncate) throw new IllegalArgumentException("Unwrapped text exceeds available width "+area);
                if (i==from) {
                    if (truncate) return i;
                    throw new IllegalArgumentException("Text area narrower than a glyph");
                }
                if (a.cp()==' ' || !wrap) return i;
                return last>from ? last : i;
            }
        }
        return items.size();
    }

    static void ellipsize(List<Letter> row, Letter dots, double area) {
        double width = dots.advance;
        for (Letter l : row) width += l.advance+l.style.letter;
        while (!row.isEmpty() && (width>area+.001 || row.get(row.size()-1).cp()==' ')) {
            Letter removed = row.remove(row.size()-1);
            width -= removed.advance+removed.style.letter;
        }
        if (dots.advance<=area+.001) row.add(dots);
    }
}
