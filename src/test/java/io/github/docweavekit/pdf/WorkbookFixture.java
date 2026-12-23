package io.github.docweavekit.pdf;

import java.io.*;
import java.util.zip.*;

/** Minimal, self-contained spreadsheet used solely as an attachment fixture. */
final class WorkbookFixture {
    private static final String XML = "http://schemas.openxmlformats.org/";
    private static final String SHEET = XML + "spreadsheetml/2006/main";
    private static final String OFFICE = XML + "officeDocument/2006/relationships";
    private static final String MIME =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.";

    private static void part(ZipOutputStream zip, String path, String xml) throws IOException {
        ZipEntry entry = new ZipEntry(path);
        entry.setTime(0);
        zip.putNextEntry(entry);
        zip.write(xml.getBytes("UTF-8"));
        zip.closeEntry();
    }

    private static String relationship(String type, String target) {
        return "<Relationships xmlns='"
                + XML
                + "package/2006/relationships'>"
                + "<Relationship Id='rId1' Type='"
                + OFFICE
                + "/"
                + type
                + "' Target='"
                + target
                + "'/></Relationships>";
    }

    static byte[] bytes() throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(data)) {
            part(
                    zip,
                    "[Content_Types].xml",
                    "<Types xmlns='"
                            + XML
                            + "package/2006/content-types'><Default Extension='rels'"
                            + " ContentType='application/vnd.openxmlformats-package.relationships+xml'/><Override"
                            + " PartName='/xl/workbook.xml' ContentType='"
                            + MIME
                            + "sheet.main+xml'/>"
                            + "<Override PartName='/xl/worksheets/sheet1.xml' ContentType='"
                            + MIME
                            + "worksheet+xml'/></Types>");
            part(zip, "_rels/.rels", relationship("officeDocument", "xl/workbook.xml"));
            part(
                    zip,
                    "xl/workbook.xml",
                    "<workbook xmlns='"
                            + SHEET
                            + "' xmlns:r='"
                            + OFFICE
                            + "'><sheets><sheet name='Cohorts' sheetId='1'"
                            + " r:id='rId1'/></sheets></workbook>");
            part(
                    zip,
                    "xl/_rels/workbook.xml.rels",
                    relationship("worksheet", "worksheets/sheet1.xml"));
            part(
                    zip,
                    "xl/worksheets/sheet1.xml",
                    "<worksheet xmlns='"
                            + SHEET
                            + "'><sheetData><row><c t='inlineStr'><is><t>Cohort</t></is></c><c"
                            + " t='inlineStr'><is><t>Requests</t></is></c></row><row><c"
                            + " t='inlineStr'><is><t>A</t></is></c><c><v>25</v></c></row><row><c"
                            + " t='inlineStr'><is><t>B</t></is></c><c><v>75</v></c></row>"
                            + "</sheetData></worksheet>");
        }
        return data.toByteArray();
    }
}
