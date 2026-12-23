package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import java.io.*;
import java.nio.file.*;

/** One set of data drives both the chart and the monthly values. */
public final class AnnualReport {
    static final String[] MONTHS = "Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec".split(" ");
    static final int[] RATE = {82, 84, 83, 86, 87, 89, 88, 91, 90, 92, 94, 96};
    static final String[] UNITS = {"Platform", "Customer care", "Fulfilment"};
    static final String[] LEADS = {"Mira Chen", "Eli Reyes", "Nora Tan"};
    static final String[] FOCUS = {
        "Keep the release window short by moving checks into the build.",
        "Route complex requests to a specialist on the first contact.",
        "Move the final pickup forward to protect the evening dispatch."
    };

    public static void main(String[] args) throws Exception {
        Path dir = Files.createDirectories(Paths.get("target/examples"));
        try (PdfWeave pdf = PdfWeave.open(dir.resolve("annual-report.pdf"))) {
            write(pdf);
        }
    }

    public static void write(PdfWeave pdf) throws IOException {
        pdf.scss(Paths.get("examples/report.scss"))
                .property("Title", "Tideline | Operations review 2026")
                .property("Author", "Tideline Operations")
                .property("ReportingYear", "2026");
        pdf.page(cover()).page(overview()).page(directory());
        for (int i = 0; i < UNITS.length; i++) pdf.page(department(i));
    }

    static Page cover() {
        // Procedural background, generated locally. Overlay text stays selectable.
        StringBuilder art =
                new StringBuilder(
                        "<svg viewBox='0 0 620 800'><defs><linearGradient id='sea' x2='0.35'"
                            + " y2='1'><stop offset='0' stop-color='#07192c'/><stop offset='.55'"
                            + " stop-color='#103a51'/><stop offset='1'"
                            + " stop-color='#006f70'/></linearGradient><linearGradient"
                            + " id='foam'><stop offset='0' stop-color='#358aab'/><stop offset='1'"
                            + " stop-color='#95f5cc'/></linearGradient></defs><rect width='620'"
                            + " height='800' fill='url(#sea)'/>");
        art.append("<circle cx='486' cy='459' r='78' fill='#ffba76'/>");
        for (int i = 0; i < 79; i++) {
            int y = 465 + i * 3;
            String d =
                    "M-10 "
                            + (y + 18)
                            + " C160 "
                            + (y - 156 + i * 2)
                            + " 255 "
                            + (y + 213 - i * 3)
                            + " 405 "
                            + (y + 45 - i)
                            + " S615 "
                            + (y - 100 + i)
                            + " 675 "
                            + (y - 28);
            if (i == 0) art.append("<path fill='#084456' d='" + d + " V810 H-10 Z'/>");
            art.append("<path fill='none' stroke='url(#foam)' stroke-width='.9' d='" + d + "'/>");
        }
        return Page.fixed(620, 800)
                .css("cover")
                .anchor("cover")
                .cover(svg(art.append("</svg>").toString()))
                .at(42, 42, 340, text("T I D E L I N E    /    OPERATIONS").css("mast"))
                .at(42, 152, 380, text("ANNUAL REVIEW     /     2026").css("season"))
                .at(40, 185, 535, text("Service\nperformance").css("headline"))
                .at(43, 329, 470, text("Delivery across three operating teams").css("deck"))
                .at(42, 741, 300, rich().jump("Explore the report", "contents"))
                .at(360, 741, 215, text("ILLUSTRATIVE DATA").css("right"));
    }

    static Page section(Page p, String name, String anchor) {
        return p.margin(36)
                .gap(15)
                .anchor(anchor)
                .header(
                        n ->
                                columns(
                                                10,
                                                text("T I D E L I N E    /    2026"),
                                                text(name).css("right"))
                                        .css("top"))
                .footer(
                        n ->
                                columns(
                                                10,
                                                rich().jump("Contents", "contents")
                                                        .add("     /     ")
                                                        .jump("Overview", "overview"),
                                                text("OPERATIONS REVIEW      /      0" + n)
                                                        .css("right"))
                                        .css("foot"));
    }

    static Component metric(String label, String value, String description, boolean dark) {
        return () ->
                stack(6, text(label).css("label"), text(value).css("number"), text(description))
                        .css(dark ? "panel dark" : "panel");
    }

    static Page overview() {
        Table t = table(1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1).css("trend").header(MONTHS);
        Cell[] values = new Cell[12], movement = new Cell[12];
        Picture up = arrow(true), down = arrow(false);
        for (int i = 0; i < 12; i++) {
            values[i] = cell(rich().bold(RATE[i] + "%"));
            movement[i] =
                    (i == 0 ? cell("-") : cell(RATE[i] > RATE[i - 1] ? up : down)).css("change");
        }
        t.row(values).row(movement);
        return section(Page.auto(760), "EXECUTIVE SUMMARY", "overview")
                .add(
                        text("Service reliability").css("title"),
                        columns(
                                16,
                                metric(
                                        "DECEMBER   /   ON TIME",
                                        "96%",
                                        "Teams completed 288 of 300 requests on time in December,"
                                                + " 14 percentage points above January.",
                                        true),
                                metric(
                                        "DECEMBER   /   TARGET",
                                        "95%",
                                        "December was the first month above target. September was"
                                                + " the last month to record a decline.",
                                        false)),
                        text("Monthly Trend").css("h2"),
                        chart(),
                        t,
                        text("Share of monthly requests completed on time. Arrows compare each"
                                        + " month with the previous month.")
                                .css("note"));
    }

    static Component chart() {
        StringBuilder svg =
                new StringBuilder(
                        "<svg viewBox='0 0 660 106'><defs><linearGradient id='fill' x2='0'"
                                + " y2='1'><stop offset='0' stop-color='#76dfba'/><stop offset='1'"
                                + " stop-color='#e7f6f0'/></linearGradient></defs>");
        StringBuilder path = new StringBuilder();
        for (int i = 0; i < 12; i++)
            path.append(i == 0 ? "M" : " L")
                    .append(17 + 57 * i)
                    .append(" ")
                    .append(10 + (96 - RATE[i]) * 5);
        svg.append(
                "<path fill='url(#fill)' d='"
                        + path
                        + " L644 102 H17 Z'/><path stroke='#007568' stroke-width='2.5' fill='none'"
                        + " d='"
                        + path
                        + "'/>");
        for (int i = 0; i < 12; i++)
            svg.append(
                    "<circle r='4' fill='#007568' stroke='white' stroke-width='1.5' cx='"
                            + (17 + 57 * i)
                            + "' cy='"
                            + (10 + (96 - RATE[i]) * 5)
                            + "'/>");
        return svg(svg.append("</svg>").toString()).css("chart");
    }

    static Picture arrow(boolean up) {
        String path = up ? "M2 13 L13 2 M4 2 H13 V11" : "M2 2 L13 13 M4 13 H13 V4";
        return svg(
                        "<svg viewBox='0 0 16 16'><path fill='none' stroke='"
                                + (up ? "#007568" : "#c14926")
                                + "' stroke-width='2.4' d='"
                                + path
                                + "'/></svg>",
                        4)
                .width(12);
    }

    static Page directory() {
        Table toc = table(1, 5, 3).css("index");
        toc.row(
                cell("02").css("id"),
                cell(rich().jump("Executive summary", "overview")),
                cell("Monthly Trend"));
        for (int i = 0; i < UNITS.length; i++)
            toc.row(
                    cell("0" + (i + 4)).css("id"),
                    cell(rich().jump(UNITS[i], "team" + i)),
                    cell(LEADS[i]));
        return section(Page.auto(620), "NAVIGATION", "contents")
                .add(
                        text("Contents").css("title"),
                        text(
                                "Select a section to open its report. Team leads appear in the"
                                        + " right column."),
                        toc,
                        rich().page("Return to cover", 1));
    }

    static Page department(int i) {
        int late = 3 + i;
        Table details =
                table(2, 1, 1, 1)
                        .header(cell("December queue").rowspan(2), cell("Requests").colspan(3))
                        .header("Total", "On time", "Late");
        for (int j = 0; j < 4; j++) {
            int missed = late / 4 + (j < late % 4 ? 1 : 0);
            details.row(
                    "Week " + (j + 1),
                    "25",
                    Integer.toString(25 - missed),
                    Integer.toString(missed));
        }
        details.row(
                cell("Total").background("#eaf6f2"),
                cell("100"),
                cell("" + (100 - late)),
                cell("" + late));
        return section(Page.fixed(620, 712), "TEAM   /   0" + (i + 1), "team" + i)
                .add(
                        text(UNITS[i]).css("title"),
                        rich().bold("Team lead     ").add(LEADS[i]),
                        columns(
                                10,
                                metric("REQUESTS", "100", "December volume", false),
                                metric("ON TIME", (100 - late) + "%", "Target 95%", true),
                                metric("LATE", "" + late, "After deadline", false)),
                        text("Weekly breakdown").css("h2"),
                        details,
                        rich().bold("Next step     ").add(FOCUS[i]));
    }
}
