package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import io.github.docweavekit.pdf.Styles.Style;
import java.util.*;

/** Atomic unless allowSplit is requested. Headers and footers are repeatable templates. */
public final class Card extends Block<Card> {
    public enum Window { NONE, MACOS_LIGHT, MACOS_DARK, WINDOWS, BROWSER, TERMINAL }
    private final Component[] children;
    private Component header,footer;
    private Window preset=Window.NONE;
    private PageDecoration decoration=PageDecoration.CONTINUOUS;
    private double gap,bar=28,diameter=9,spacing=6;
    private String title="",background,font,alignment="center";
    private String[] colors={"#ff6059","#ffbd44","#28c840"};
    private boolean repeat;

    Card(Component[] children) {
        super("card");
        this.children=children.clone();
        together=true;
    }
    public Card gap(double pt) { gap=nonnegative(pt); return this; }
    public Card header(Component value) { header=Objects.requireNonNull(value); return this; }
    public Card footer(Component value) { footer=Objects.requireNonNull(value); return this; }
    public Card allowSplit() { together=false; return this; }
    public Card repeatHeader() { repeat=true; return this; }
    public Card pageDecoration(PageDecoration value) { decoration=Objects.requireNonNull(value); return this; }
    public Card window(Window value) { preset=Objects.requireNonNull(value); return this; }
    public Card macos() { return window(Window.MACOS_LIGHT); }
    public Card title(String value) { title=Objects.requireNonNull(value); return this; }
    public Card titleHeight(double pt) { bar=positive(pt); return this; }
    public Card titleBackground(String color) { background=color; return this; }
    public Card titleFont(String alias) { font=alias; return this; }
    public Card titleAlign(String value) {
        if (!value.matches("left|center|right")) throw new IllegalArgumentException("Unknown title alignment");
        alignment=value;
        return this;
    }
    public Card controls(double size,double gap,String a,String b,String c) {
        diameter=positive(size);
        spacing=nonnegative(gap);
        colors=new String[]{a,b,c};
        return this;
    }

    private Component titleBar() {
        if (header!=null || preset==Window.NONE) return header;
        boolean dark=preset==Window.MACOS_DARK || preset==Window.TERMINAL;
        String ink=dark ? "#ecedf0" : "#353941";
        String fill=background!=null ? background : dark ? "#30343b" : "#e9ebef";
        double inset=16+3*diameter+2*spacing;
        PdfStyle label=PdfStyle.style().color(ink).align(alignment).fontSize(10).lineHeight(1.2);
        if (font!=null) label=label.font(font);
        Component caption=text(title).style(label).maxLines(1).ellipsis().fixedHeight(bar);
        return responsive(ctx->{
            double room=ctx.width()-2*inset;
            if (room<=0) throw new IllegalArgumentException("Title bar too narrow for controls");
            return overlay(canvas(bar,d->{
                d.fillRect(0,0,d.width,bar,fill);
                double y=bar/2;
                if (preset==Window.WINDOWS) {
                    double a=d.width-10-diameter,b=a-spacing-diameter;
                    d.line(a,y-4,a+8,y+4,ink,1);
                    d.line(a,y+4,a+8,y-4,ink,1);
                    d.strokeRect(b,y-4,8,8,ink,1);
                    d.line(b-spacing-diameter,y,b-spacing,y,ink,1);
                } else {
                    for (int i=0;i<3;i++)
                        d.fillCircle(9+diameter/2+i*(diameter+spacing),y,diameter/2,colors[i]);
                    if (preset==Window.BROWSER && d.width>2*inset)
                        d.fillRoundRect(inset,y-bar*.31,d.width-2*inset,bar*.62,bar*.25,"white");
                    if (preset==Window.TERMINAL) {
                        d.line(inset,y-3,inset+4,y,ink,1);
                        d.line(inset+4,y,inset,y+3,ink,1);
                    }
                }
            }),center(caption).width(room));
        });
    }
    private Bands templates() {
        Bands b=new Bands();
        b.first=titleBar();
        if (repeat) b.next=b.first;
        b.footer=footer;
        return b;
    }

    @Override Box content(PdfWeave pdf,Style style,double width) {
        Sequence body=Blocks.flow(gap,children);
        body.bands=templates();
        return body.content(pdf,style,width);
    }
    @Override void flow(Flow flow) {
        Flow body=new Flow(flow,flow.current,gap,keep,decoration);
        body.preferWhole=avoid;
        body.bands(templates());
        body.render(Arrays.asList(children));
        body.finish();
    }
}
