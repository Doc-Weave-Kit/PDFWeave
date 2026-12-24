package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.ReportTheme.*;
import java.nio.file.*;

/** A reusable vector chart. All coordinates inside the callback are local points. */
public final class CanvasReport {
    static Component trend(double... values) {
        return () -> canvas("38mm", d -> {
            d.fillRoundRect(0,0,d.width,d.height,8,"#EDF5FA");
            d.text("DELIVERY RATE",16,12,150,BASE.bold().fontSize("12px"));
            d.text("Last 6 weeks",d.width-130,12,114,BASE.right().fontSize(9));
            double bottom = d.height - 16;
            d.translate(16,0,plot -> {
                double w = plot.width - 32;
                plot.line(0,bottom,w,bottom,"#BCD4E3",1);
                double step = w / values.length;
                for (int i=0; i<values.length; i++) {
                    double x = step * (i + .5);
                    double y = bottom - (bottom-45) * values[i] / 100;
                    plot.fillRoundRect(x-11,y,22,bottom-y,3,"#007568");
                    plot.text((int)values[i]+"%",x-18,y-14,36,BASE.center().fontSize(9));
                }
            });
        }).clip();
    }

    public static void main(String[] args) throws Exception {
        Path path = Paths.get("target/examples/canvas.pdf");
        Files.createDirectories(path.getParent());
        PdfWeave.write(path, pdf -> pdf.page(Page.auto("155mm").margin(20).gap(12).add(
            text("Weekly operations").style(HEADER).padding(10),
            trend(62,74,68,85,91,96),
            table(fixed("32mm"),auto()).width("100%")
                .row(cell("Region").style(HEADER),cell("Status").style(HEADER))
                .row(cell("North").style(BASE),cell(rich().span("On target",BASE.bold())
                    .span("   /   96%", BASE.italic()).runOffset(0,0))))));
    }
}
