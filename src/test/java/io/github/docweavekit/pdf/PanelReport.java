package io.github.docweavekit.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PdfStyle.style;

/** Render the same dashboard using four shadow settings on two backgrounds. */
public final class PanelReport {
    private static final String NAVY="#19324b", TEAL="#087f78";
    private static final PdfStyle LABEL=style().fontSize(10).bold();
    private static final PdfStyle NUMBER=style().fontSize(24).bold();

    private static BufferedImage chart() {
        BufferedImage image=new BufferedImage(800,176,BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g=image.createGraphics();
        try {
            g.setColor(Color.decode(NAVY));
            g.fillRect(0,0,800,176);
            for (int i=0;i<40;i++) {
                int h=(int)(40+2*i+28*Math.sin(i*.5));
                g.setColor(Color.decode(i<30 ? "#61bcb7" : "#f0bd64"));
                g.fillRect(7+20*i,164-h,12,h);
            }
        } finally { g.dispose(); }
        return image;
    }

    private static Component kpi(Shadow shadow,boolean dark) {
        String ink=dark ? "white" : NAVY;
        return card(text(dark ? "OPEN REQUESTS" : "RESOLVED").style(LABEL.color(ink)),
                text(dark ? "1,206" : "8,734").style(NUMBER.color(ink)))
                .gap(4).padding(16).radius(12).shadow(shadow)
                .style(style().background(dark ? NAVY : "white").set("border","0.4 solid #dce4ec"));
    }
    static void render(Path path) throws Exception {
        BufferedImage screenshot=chart();
        try (PdfWeave pdf=PdfWeave.open(path)) {
            for (int i=0;i<4;i++) {
                ShadowMode mode=ShadowMode.values()[Math.min(i,2)];
                int dpi=i==3 ? 216 : 144;
                Shadow shared=Shadow.of(s->s.mode(mode).dpi(dpi));
                Shadow reverse=Shadow.of(s->s.mode(mode).dpi(dpi).offset(-4,-3).blur(10)
                        .spread(2).color("#126c80").opacity(.32));
                for (boolean pattern:new boolean[]{false,true}) {
                    Component content=flow(22,
                        text("PDFWEAVE    /    PANEL STUDIES").style(LABEL.color(TEAL).letterSpacing(1)),
                        text(mode.name()+(i>=2 ? "   /   "+dpi+" dpi" : "")).style(NUMBER.color(NAVY)),
                        columns(24,kpi(shared,false),kpi(shared,true)),
                        table(2,1,1).header("Service","Open","Resolved").row("Payments","218","2,420")
                                .row("Accounts","646","4,102").row("Cards","342","2,212")
                                .cellPadding(8,12).layout(TableLayout.HORIZONTAL)
                                .headerStyle(LABEL.color("white").background(TEAL))
                                .bodyStyle(style().background("white")).alternateBackground("#edf6f5")
                                .radius(14,3,14,3).shadow(shared),
                        card(image(screenshot).fitWidth()).macos().title("Activity by hour").radius(10).shadow(shared),
                        text("CUSTOM OFFSET    /    -4, -3 pt").style(LABEL.color(TEAL)),
                        image(screenshot).fitWidth().radiusTop(14).radiusBottomRight(16).shadow(reverse));
                    Component sheet=pattern ? overlay(content,center(canvas(580,d->{
                        for (int x=2;x<d.width;x+=12) for (int y=2;y<d.height;y+=12)
                            d.fillCircle(x,y,.65,"#d1dfe7");
                    })).zIndex(-1)).style(style().background("#f4f8fa")) : content;
                    pdf.page(Page.fixed(520,764).margin(32).add(sheet));
                }
            }
        }
    }

    static void enterprise(Path path) throws Exception {
        Heading summary=heading(1,"overview","Operating summary");
        Heading records=heading(2,"records","Regional detail").keepWithNext();
        int[] calls={0};
        try (PdfWeave pdf=PdfWeave.open(path)) {
            pdf.debugLayout(Paths.get("target/enterprise.json"),120);
            pdf.page(Page.a4().add(text("Service operations").style(NUMBER),toc(summary,records)));
            pdf.page(Page.fixed(420,360).margin(28).gap(14)
                    .footer(n->row(text("Page "+n+" of").flex(1),totalPages().basis(fixed(54))))
                    .add(summary,responsive(ctx->ctx.width()>300 ? columns(18,kpi(Shadow.SMALL,false),
                            kpi(Shadow.SMALL,true)) : kpi(Shadow.SMALL,false)),records,
                        each(Arrays.asList("West","East"),region->card(
                            table(2,1).header("Request","Amount").layout(TableLayout.HORIZONTAL)
                            .rows(Collections.nCopies(35,region),value->{
                                int n=++calls[0];
                                return new Cell[]{cell(value+" "+n),cell(Integer.toString(n)).data(n)};
                            }).pageFooter(18,rows->text("Subtotal  "+rows.stream()
                                    .mapToInt(r->r[1].dataAs(Integer.class)).sum()).style(LABEL)))
                            .header(row(text(region).style(LABEL.color("white"))).padding(8).style(style().background(TEAL)))
                            .repeatHeader().allowSplit().radiusTop(8).pageDecoration(PageDecoration.CLONE))));
        }
        Checks.check(calls[0]==70,"one mapper call per data row");
    }
    public static void main(String[] args) throws Exception {
        render(Paths.get("target/panel-comparison.pdf"));
        enterprise(Paths.get("target/enterprise.pdf"));
    }
}
