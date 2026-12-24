package io.github.docweavekit.pdf;

import java.nio.file.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PdfStyle.style;

public final class SymbolReport {
    public static void main(String[] args) throws Exception {
        Path path=Paths.get("target/examples/symbols.pdf");
        Files.createDirectories(path.getParent());
        PdfWeave.write(path,pdf -> {
            if (args.length>0) pdf.wingdings(Paths.get(args[0]));
            pdf.page(Page.auto(420).margin(26).gap(14).add(
                    text("Right arrow reference").style(style().bold().size(22).color("#143852")),
                    sample(1,0xd8,"Half-filled arrowhead"),
                    sample(3,0x5b,"Lower shading"),
                    sample(3,0x5d,"Upper shading"),
                    sample(3,0x5f,"Right shading"),
                    sample(3,0x61,"Left shading"),
                    rich().add("Pending   ").wingdings(1,0xd8).add("   Approved   ").wingdings(2,0x52)
                            .padding(12).style(style().size(15).background("#DCEFEF"))));
        });
    }
    private static Component sample(int set,int slot,String title) {
        return row(8,Wingdings.symbol(set,slot).style(style().size(42).color("#087775")).width(60),
                stack(3,text(title).style(style().bold().size(14)),
                        text(String.format("%s    /    0x%02X    /    %d",Wingdings.family(set),slot,slot))
                                .style(style().color("#51687A")))).alignItems(AlignItems.CENTER);
    }
}
