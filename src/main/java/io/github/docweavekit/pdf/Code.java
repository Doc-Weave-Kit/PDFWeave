package io.github.docweavekit.pdf;

import java.awt.Color;
import java.util.*;
import java.util.function.Supplier;
import static io.github.docweavekit.pdf.Blocks.*;
import io.github.docweavekit.pdf.Styles.Style;
import io.github.docweavekit.pdf.TextLayout.Letter;

/** Single source string, one logical line of lexer state and one fragment of visual rows. */
public final class Code extends Block<Code> {
    private final String source;
    private Language language=Language.PLAIN;
    private CodeTheme theme=CodeTheme.GITHUB_LIGHT;
    private Supplier<Lexer> custom;
    private int tab=4,start=1;
    private double gutter;
    private boolean numbers,wrap=true;
    private final Map<Integer,Color> selected=new HashMap<>();

    Code(String source) {
        super("code");
        this.source=Objects.requireNonNull(source);
    }
    public Code language(Language value) { language=Objects.requireNonNull(value); custom=null; return this; }
    public Code lexer(Supplier<Lexer> factory) { custom=Objects.requireNonNull(factory); return this; }
    public Code theme(CodeTheme value) { theme=Objects.requireNonNull(value); return this; }
    public Code fontSize(double pt) { return style(PdfStyle.style().fontSize(positive(pt))); }
    public Code lineHeight(double multiple) { return style(PdfStyle.style().lineHeight(positive(multiple))); }
    public Code background(String color) { return style(PdfStyle.style().background(color)); }
    public Code lineNumbers() { numbers=true; return this; }
    public Code startLine(int value) { positive(value); start=value; return this; }
    public Code gutter(double pt) { gutter=positive(pt); return this; }
    public Code tabWidth(int value) {
        if (value<1 || value>64) throw new IllegalArgumentException("Tab width must be 1..64");
        tab=value;
        return this;
    }
    public Code wrap(boolean value) { wrap=value; return this; }
    public Code highlight(int line,String color) {
        positive(line);
        selected.put(line,Objects.requireNonNull(Styles.color(color)));
        return this;
    }
    public Code added(int line) { return highlight(line,"#dafbe1"); }
    public Code deleted(int line) { return highlight(line,"#ffebe9"); }

    @Override Style style(PdfWeave pdf,Style parent) {
        Style s=super.style(pdf,parent);
        s.family="Courier";
        s.align="left";
        s.size=10;
        s.leading=1.45;
        s.letter=s.word=0;
        s.color=Styles.color(theme.foreground);
        s.bg=Styles.color(theme.background);
        if (inline!=null) inline.apply(s);
        return s;
    }
    @Override void flow(Flow f) {
        Flow body=new Flow(f,f.current,0,keep,PageDecoration.CLONE);
        new Scan(f.pdf,f.current).layout(body,0);
        body.finish();
    }
    @Override Box content(PdfWeave pdf,Style style,double width) {
        return new Scan(pdf,style).layout(null,width);
    }

    private final class Scan {
        final PdfWeave pdf;
        final Style base,number;
        final Lexer lexer;
        final Color gutterColor=Styles.color(theme.gutter);
        final EnumMap<Lexer.Kind,Style> styles=new EnumMap<>(Lexer.Kind.class);
        final EnumMap<Lexer.Kind,Fonts.GlyphSource> fonts=new EnumMap<>(Lexer.Kind.class);
        final double column;
        final List<Box> atomic=new ArrayList<>();
        double used;
        Scan(PdfWeave pdf,Style style) {
            this.pdf=pdf;
            lexer=custom==null ? new SourceLexer(language,pdf.out::checkpoint,Collections.emptyList()) : custom.get();
            base=pdf.styles.resolve(style,"code-line","");
            number=base.snapshot();
            number.color=Styles.color(theme.numbers);
            number.align="right";
            for (Lexer.Kind kind:Lexer.Kind.values()) {
                Style s=base.snapshot();
                PdfStyle token=theme.get(kind);
                if (token!=null) token.apply(s);
                styles.put(kind,s);
                fonts.put(kind,pdf.fonts.resolve(s.family,s.bold,s.italic));
            }
            int digits=Math.max(3,Long.toString((long)start+source.length()).length());
            double advance=0;
            Fonts.GlyphSource face=pdf.fonts.resolve(number.family,number.bold,number.italic);
            if (numbers) for (int i=48;i<=57;i++)
                advance=Math.max(advance,face.glyph(i,pdf.out).width*number.size/1000);
            double required=advance*digits+12;
            column=!numbers ? 0 : gutter==0 ? required : gutter;
            if (numbers && column<required-.001) throw new IllegalArgumentException("Gutter too narrow");
        }
        Box layout(Flow f,double width) {
            int pos=0;
            long no=start;
            while (true) {
                pdf.out.checkpoint();
                int end=pos;
                while (end<source.length() && source.charAt(end)!='\n' && source.charAt(end)!='\r') {
                    if ((end&1023)==0) pdf.out.checkpoint();
                    end++;
                }
                String line=source.substring(pos,end);
                render(f,width,line,no++);
                if (end==source.length()) break;
                pos=end+1;
                if (source.charAt(end)=='\r' && pos<source.length() && source.charAt(pos)=='\n') pos++;
            }
            return f==null ? Box.stack(atomic,0) : Box.HIDDEN;
        }
        void render(Flow f,double fixed,String line,long no) {
            List<Lexer.Token> tokens=lexer.tokens(line);
            int offset=0,index=0,spaces=0,logical=0;
            boolean first=true;
            do {
                pdf.out.checkpoint();
                double width=f==null ? fixed : f.width;
                double room=positive(width-column);
                int saved=offset,token=index,indent=spaces,col=logical;
                double usedWidth=0;
                List<Letter> letters=new ArrayList<>();
                while (offset<line.length()) {
                    if ((offset&1023)==0) pdf.out.checkpoint();
                    while (tokens.get(index).end<=offset) index++;
                    Lexer.Kind kind=tokens.get(index).kind;
                    Style s=styles.get(kind);
                    int cp=line.codePointAt(offset);
                    if (cp=='\t' && spaces==0) spaces=tab-logical%tab;
                    Letter l=new Letter(fonts.get(kind).glyph(spaces>0 ? 32 : cp,pdf.out),s,null);
                    double advance=l.advance+(letters.isEmpty() ? 0 : letters.get(letters.size()-1).style.letter);
                    if (usedWidth+advance>room+.001) {
                        if (!wrap || letters.isEmpty()) throw new IllegalArgumentException("Code exceeds width at line "+no);
                        break;
                    }
                    letters.add(l);
                    usedWidth+=advance;
                    logical++;
                    if (spaces==0 || --spaces==0) offset+=Character.charCount(cp);
                }
                Box row=row(letters,no,first,width);
                if (f!=null) {
                    if (row.h>f.remaining()+.001) {
                        f.next(row.h,", source line "+no);
                        if (width!=f.width) {
                            offset=saved; index=token; spaces=indent; logical=col;
                            continue;
                        }
                    }
                    f.add(row);
                } else {
                    used+=row.h;
                    checkHeight(pdf,used);
                    atomic.add(row);
                }
                first=false;
            } while (offset<line.length());
        }
        Box row(List<Letter> letters,long no,boolean first,double width) {
            Box body=TextPainter.line(letters,base,width-column,false);
            Color fill=no<=Integer.MAX_VALUE ? selected.get((int)no) : null;
            Box lineNumber=Box.HIDDEN;
            if (numbers && first) {
                List<Letter> digits=new ArrayList<>();
                Fonts.GlyphSource face=pdf.fonts.resolve(number.family,number.bold,number.italic);
                for (char ch:Long.toString(no).toCharArray()) digits.add(new Letter(face.glyph(ch,pdf.out),number,null));
                lineNumber=TextPainter.line(digits,number,column-6,false);
            }
            Box label=lineNumber;
            return new Box(body.h,body.baseline,(c,x,y)->{
                if (column>0) c.fill(gutterColor,x,y,column-3,body.h);
                if (fill!=null) c.fill(fill,x+Math.max(0,column-3),y,width-Math.max(0,column-3),body.h);
                label.draw(c,x,y);
                body.draw(c,x+column,y);
            });
        }
    }
}
