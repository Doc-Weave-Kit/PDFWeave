package io.github.docweavekit.pdf;

import io.github.docweavekit.pdf.Blocks.*;
import io.github.docweavekit.pdf.Styles.Style;
import java.util.*;

/** A single layout pass shared by measured blocks and paginated text. */
final class TextLayout {
    private final Text text;
    private final PdfWeave pdf;
    private final Style base;
    private final List<Box> boxes = new ArrayList<>();
    private final List<Double> gaps = new ArrayList<>();
    private final NavigableSet<Integer> boundaries = new TreeSet<>();

    // Keep source positions only when a page rule can change the available width.
    private static final class Paragraph {
        final List<Letter> letters;
        final Style style;
        Paragraph(List<Letter> letters, Style style) {
            this.letters = letters;
            this.style = style;
        }
    }
    private final List<Paragraph> paragraphs = new ArrayList<>();
    private final List<Integer> offsets = new ArrayList<>();
    private boolean responsive, movable;
    private int previousLines,limit;

    TextLayout(Text text, PdfWeave pdf, Style base) {
        this.text = text;
        limit=text.limit;
        this.pdf = pdf;
        this.base = base;
    }

    static final class Letter {
        final Fonts.Glyph glyph;
        final Style style;
        final String action;
        final double advance;
        final boolean breakBefore;
        Letter(Fonts.Glyph glyph, Style style, String action) {
            this(glyph,style,action,false);
        }
        Letter(Fonts.Glyph glyph,Style style,String action,boolean breakBefore) {
            this.breakBefore=breakBefore;
            this.glyph = glyph;
            this.style = style;
            this.action = action;
            advance = glyph.width*style.size/1000 + (glyph.cp == ' ' ? style.word : 0);
        }
        int cp() { return glyph.cp; }
    }

    private Style runStyle(Run run, Style parent) {
        Style s = run.style(pdf,parent);
        s.dx = run.dx;
        s.dy = run.dy;
        if (s.script != 0) {
            s.dy += s.size * (s.script > 0 ? -.34 : .21);
            s.size *= .7;
        }
        return s;
    }

    double[] intrinsic() {
        double widest = 0, minimum = 0, line = base.firstIndent, tracking = 0;
        Style paragraph = base;
        for (int index = 0; index < text.runs.size(); index++) {
            if (text.paragraphs != null && text.paragraphs.containsKey(index)) {
                if (index > 0) widest = Math.max(widest,line);
                paragraph = text.paragraphStyle(pdf,base,index);
                line = paragraph.firstIndent;
                tracking = 0;
            }
            Run run = text.runs.get(index);
            Style s = runStyle(run,paragraph);
            Fonts.GlyphSource face = pdf.fonts.resolve(s.family,s.bold,s.italic);
            String value = run.normalized();
            for (int i=0; i<value.length();) {
                if ((i & 255)<2) pdf.out.checkpoint();
                int cp = value.codePointAt(i);
                i += Character.charCount(cp);
                if (cp==0x200b) continue;
                if (cp == '\n') {
                    widest = Math.max(widest,line);
                    if (!paragraph.wrap) minimum = Math.max(minimum,line);
                    line = paragraph.hanging;
                    tracking = 0;
                } else {
                    double w = face.glyph(cp,pdf.out).width*s.size/1000 + (cp==' ' ? s.word : 0);
                    line += tracking+w;
                    tracking = s.letter;
                    minimum = Math.max(minimum, w+Math.max(paragraph.firstIndent,paragraph.hanging));
                }
            }
            if (!paragraph.wrap) minimum = Math.max(minimum,line);
        }
        return new double[]{minimum,Math.max(minimum,Math.max(widest,line))};
    }

    private void layout(double width) {
        Style paragraph = base;
        List<Letter> letters = new ArrayList<>();
        boolean opportunity=false;
        for (int i=0; i<text.runs.size(); i++) {
            if (text.paragraphs != null && text.paragraphs.containsKey(i)) {
                if (i>0) {
                    save(letters,paragraph,width,true);
                    if (!responsive && boxes.size()>=limit) break;
                    letters = new ArrayList<>();
                }
                paragraph = text.paragraphStyle(pdf,base,i);
                opportunity=false;
            }
            Run run = text.runs.get(i);
            Style style = runStyle(run,paragraph);
            Fonts.GlyphSource face = pdf.fonts.resolve(style.family,style.bold,style.italic);
            String value = run.normalized();
            for (int pos=0; pos<value.length();) {
                if ((pos & 255)<2) pdf.out.checkpoint();
                int cp = value.codePointAt(pos);
                pos += Character.charCount(cp);
                if (cp==0x200b) { opportunity=true; continue; }
                letters.add(cp=='\n' ? null : new Letter(face.glyph(cp,pdf.out),style,run.action,opportunity));
                opportunity=false;
            }
        }
        if (responsive || boxes.size()<limit) save(letters,paragraph,width,false);
        boundaries.add(boxes.size());
    }

    private void save(List<Letter> letters, Style style, double width, boolean more) {
        if (responsive) paragraphs.add(new Paragraph(letters,style));
        if (boxes.size()<limit) paragraph(letters,style,width,more,0);
    }

    private void paragraph(List<Letter> letters, Style style, double width, boolean more, int start) {
        if (start == 0 || boxes.isEmpty()) boundaries.add(boxes.size());
        boolean first = start == 0;
        do {
            pdf.out.checkpoint();
            double indent = first ? style.firstIndent : style.hanging;
            double area = Blocks.positive(width-indent);
            if (responsive) offsets.add(start);
            boolean last = previousLines+boxes.size()+1 == limit;
            int end = LineBreaker.end(letters,start,area,style.wrap,last);
            boolean hard = end < letters.size() && letters.get(end)==null;
            boolean soft = end < letters.size() && !hard;
            List<Letter> row = new ArrayList<>(letters.subList(start,end));
            boolean truncated = last && (end < letters.size() || more);
            if (truncated && (text.dots || base.overflow==Blocks.Overflow.ELLIPSIS)) {
                Style tail = row.isEmpty() ? style : row.get(row.size()-1).style;
                Fonts.GlyphSource face = pdf.fonts.resolve(tail.family,tail.bold,tail.italic);
                Letter dots = new Letter(face.glyph(0x2026,pdf.out),tail,null);
                LineBreaker.ellipsize(row,dots,area);
            }
            gaps.add(first ? style.paragraphGap : 0d);
            boxes.add(TextPainter.line(row,style,area,!truncated && (soft || style.justifyLast))
                    .shift(indent,0));
            if (last || end == letters.size()) return;
            first = false;
            start = hard ? end+1 : end;
            if (soft) {
                while (start<letters.size() && letters.get(start)!=null && letters.get(start).cp()==' ') start++;
                if (start==letters.size()) return;
            }
        } while (true);
    }

    private double gap(int index, int from) {
        return index == from ? 0 : base.lineGap + gaps.get(index);
    }

    private Box group(int from,int to) {
        List<Box> part = new ArrayList<>();
        for (int i=from;i<to;i++) {
            double gap = gap(i,from);
            if (gap>0) part.add(new Box(gap,(c,x,y)->{}));
            part.add(boxes.get(i));
        }
        return Box.stack(part,0).shift(text.dx,text.dy);
    }

    Box measure(double width) {
        layout(width);
        if (base.overflow==Blocks.Overflow.ELLIPSIS && Double.isFinite(base.contentLimit())) {
            double h=0;
            for (int i=0;i<boxes.size();i++) {
                h+=gap(i,0)+boxes.get(i).h;
                if (h<=base.contentLimit()+.001) continue;
                if (i==0) throw new IllegalArgumentException("No room for one complete line");
                limit=i;
                boxes.clear();
                gaps.clear();
                boundaries.clear();
                layout(width);
                break;
            }
        }
        return group(0,boxes.size());
    }

    private int legalEnd(int start,int end,int orphans,int widows) {
        if (boundaries.contains(end)) return end;
        int from = Math.max(start,boundaries.floor(end));
        end = Math.min(end,boundaries.higher(end)-widows);
        return end-from < orphans ? from : end;
    }

    private void remainder(TextLayout target, int start, double width) {
        int para = boundaries.headSet(start,true).size()-1;
        int offset = offsets.get(start);
        if (target == this) {
            boxes.subList(start,boxes.size()).clear();
            gaps.subList(start,gaps.size()).clear();
            offsets.subList(start,offsets.size()).clear();
            boundaries.tailSet(start,false).clear();
        } else target.previousLines = start;
        for (int i=para;i<paragraphs.size() && target.previousLines+target.boxes.size()<limit;i++) {
            Paragraph p = paragraphs.get(i);
            target.paragraph(p.letters,p.style,width,i+1<paragraphs.size(),i==para ? offset : 0);
        }
        target.boundaries.add(target.boxes.size());
    }

    private Box fragment(int from,int to,double width) {
        Box b = group(from,to).wrap(base,width);
        if (movable && to == boxes.size()) {
            b.resize = available -> {
                double w = base.constrain(available);
                TextLayout tail = new TextLayout(text,pdf,base);
                remainder(tail,from,base.inner(w));
                return tail.group(0,tail.boxes.size()).wrap(base,w);
            };
        }
        return b;
    }

    void flow(Flow f,int orphans,int widows) {
        responsive = f.variable;
        movable = responsive && (f.movable || text.keep);
        double width = base.inner(f.width);
        layout(width);
        if (text.avoid && f.canAdvance()) {
            double h=base.height(group(0,boxes.size()).h);
            if (h>f.remaining()+.001) f.next(h,", avoidBreak");
        }
        for (int start=0; start<boxes.size();) {
            double available = base.inner(f.width);
            if (available != width) {
                width = available;
                remainder(this,start,width);
            }
            int end = start;
            double h = 0;
            while (end<boxes.size()) {
                double next = h + gap(end,start) + boxes.get(end).h;
                if (base.height(next)>f.remaining()+.001) break;
                h = next;
                end++;
            }
            end = legalEnd(start,end,orphans,widows);
            if (end<=start) {
                int count = boundaries.higher(start)-start;
                int min = Math.min(count,orphans);
                if (count-min<widows) min = count;
                f.next(base.height(group(start,start+min).h),", line "+(start+1));
                continue;
            }
            f.add(fragment(start,end,f.width));
            if (text.keep && end==boxes.size() && end>start+1) {
                int cut = legalEnd(start,end-1,orphans,widows);
                if (cut>start) f.allowSplit(group(start,cut).wrap(base,f.width),fragment(cut,end,f.width));
            }
            start=end;
            if (start<boxes.size()) f.next(base.height(boxes.get(start).h),", line "+(start+1));
        }
    }
}
