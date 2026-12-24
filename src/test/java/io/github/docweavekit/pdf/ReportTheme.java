package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.PdfStyle.style;
import static io.github.docweavekit.pdf.Theme.theme;

public final class ReportTheme {
    public static final PdfStyle BASE = style().font("Helvetica").fontSize(11).color("#17365D");
    public static final PdfStyle HEADER = BASE.derive().bold().background("#17365D").color("#FFFFFF");

    static Theme report() {
        String ink = "#102d42", teal = "#007568", wash = "#eaf6f2", line = " solid #c8dcd9";
        PdfStyle bold = style().bold(true);
        PdfStyle right = style().set("text-align","right");
        PdfStyle center = style().set("text-align","center");
        PdfStyle detail = style().set("padding","8").size(11).set("border-bottom","0.6"+line);
        PdfStyle trend = center.set("padding","6 2").size(10);
        return theme()
            .element("page",style().color(ink).size(12).set("line-height","1.32"))
            .role("link",style().color(teal)).role("right",right).role("center",center)
            .role("label",bold.color(teal).size(10))
            .role("title",bold.size(32).set("line-height","1.12"))
            .role("h2",bold.size(19)).role("note",style().size(10).color("#496575"))
            .role("top",bold.set("border-bottom","1 solid "+teal).set("padding-bottom","10").size(10))
            .role("foot",style().set("border-top","1"+line).set("padding-top","10").size(10).color("#496575"))
            .role("cover",style().color("white"))
            .within("cover",null,"mast",bold.size(15))
            .within("cover",null,"season",bold.size(13).color("#80f2ce"))
            .within("cover",null,"headline",bold.size(59).set("line-height","1.02"))
            .within("cover",null,"deck",style().size(16).color("#c3e8e9"))
            .within("cover","span","link",style().color("white"))
            .role("panel",style().background(wash).set("padding","16").set("min-height","134").set("border-top","2 solid "+teal))
            .within("panel",null,"number",bold.size(34).set("line-height","1.05"))
            .role("dark",style().background(ink).color("white").set("border-top","2 solid "+ink))
            .within("dark",null,"label",style().color("#80f2ce"))
            .role("chart",style().background("#f3f8f8").set("padding","12"))
            .element("th",detail.background(ink).color("white"))
            .element("td",detail).role("num",right)
            .within("trend","th",null,trend).within("trend","td",null,trend)
            .within("trend",null,"change",style().background(wash))
            .within("index","td",null,style().set("padding","16 4").size(15))
            .within("index",null,"id",bold.color(teal))
            .within("tree","td",null,center.set("padding","0").set("min-height","18").set("border","none"))
            .within("tree",null,"node",bold.background(wash).set("padding","8 0"));
    }

    static Theme layout() {
        String ink = "#112f45", jade = "#08786b";
        PdfStyle big = style().size(22).bold(true);
        return theme()
            .role("findings",style().set("tree-align","center").set("level-gap","36").set("sibling-gap","14"))
            .within("findings","node",null,style().set("padding","11 16").background("#eff6f8")
                    .set("border","1 solid #c8dce1").set("border-radius","8").size(11)
                    .set("text-align","center").set("vertical-align","middle"))
            .within("findings",null,"amount",big.set("line-height","1.05"))
            .within("findings","node","all",style().background(ink).color("white").set("border","none"))
            .within("findings","node","late",style().background("#fff0e8").color("#ac402d").set("border-color","#f0aa86"))
            .within("findings","node","done",style().background("#e7f7ef").color(jade).set("border-color","#92d1ba"))
            .within("findings","connector",null,style().set("line-type","orthogonal").set("stroke","#5b7a8b")
                    .set("stroke-width","1.5").set("stroke-radius","7").set("arrow-end","triangle")
                    .set("arrow-size","7").set("arrow-gap","3"))
            .within("choices","node",null,style().set("min-width","66").set("min-height","34").size(10)
                    .bold(true).background("#e6f4f0").set("border-radius","5"))
            .within("choices","node","source",style().color("white").background(ink))
            .role("sample",style().set("padding","14").set("border","0.7 solid #c8dce1").set("border-radius","10").set("min-height","182"))
            .role("chip",style().background("#f3f7f8").set("padding","12").set("border-radius","6"))
            .role("narrow",style().size(11)).role("figure",big)
            .role("measurements",style().background("#e8f1f4").set("border-radius","7"))
            .within("measurements","th",null,style().background(ink).set("border","none"))
            .within("measurements","td",null,style().background("white").set("border-bottom","0.6 solid #d5e4e7"))
            .within("rhythm","th",null,style().background(jade))
            .within("rhythm","td",null,style().background("#f2f8f7").set("vertical-align","top"));
    }
}
