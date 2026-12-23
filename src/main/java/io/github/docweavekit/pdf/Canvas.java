package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.PdfOutput.*;

import io.github.docweavekit.pdf.Styles.*;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Canvas {
    final PdfWeave pdf;
    final double height;
    final StringBuilder ops = new StringBuilder(), annots = new StringBuilder();
    final Set<Integer> fonts = new LinkedHashSet<>(), images = new LinkedHashSet<>();

    Canvas(PdfWeave pdf, double height) {
        this.pdf = pdf;
        this.height = height;
    }

    private static String rgb(Color color) {
        return n(color.getRed() / 255d)
                + " "
                + n(color.getGreen() / 255d)
                + " "
                + n(color.getBlue() / 255d);
    }

    private String point(double x, double y) {
        return n(x) + " " + n(height - y);
    }

    void fill(Color bg, double x, double y, double w, double h) {
        if (bg != null)
            ops.append(rgb(bg) + " rg " + point(x, y + h) + " " + n(w) + " " + n(h) + " re f\n");
    }

    void edges(Style s, double x, double y, double w, double h) {
        double[] xp = {x, x + w, x + w, x, x}, yp = {y, y, y + h, y + h, y};
        for (int i = 0; i < 4; i++) {
            Stroke stroke = s.edge[i];
            if (stroke != null && stroke.visible && stroke.color != null && stroke.width > 0)
                line(stroke.color, stroke.width, xp[i], yp[i], xp[i + 1], yp[i + 1]);
        }
    }

    void line(Color color, double width, double x, double y, double xx, double yy) {
        ops.append(
                rgb(color)
                        + " RG "
                        + n(width)
                        + " w "
                        + point(x, y)
                        + " m "
                        + point(xx, yy)
                        + " l S\n");
    }

    void text(int font, String codes, double x, double y, Style s) {
        fonts.add(font);
        ops.append(
                "BT /F"
                        + font
                        + " "
                        + n(s.size)
                        + " Tf "
                        + rgb(s.color)
                        + " rg "
                        + point(x, y)
                        + " Td <"
                        + codes
                        + "> Tj ET\n");
    }

    void link(String action, double x, double y, double w, double h) {
        String key = action.substring(action.indexOf(':') + 1);
        String body = "/Subtype /Link /Border [0 0 0] ";
        if (action.startsWith("url:"))
            body += "/A << /S /URI /URI <" + hex(key.getBytes(StandardCharsets.US_ASCII)) + "> >>";
        else if (action.startsWith("file:")) {
            Integer file = pdf.files.get(key);
            if (file == null) throw new IllegalArgumentException("Attach before linking: " + key);
            if (key.toLowerCase(Locale.ROOT).endsWith(".pdf"))
                body +=
                        "/A << /S /GoToE /D [0 /Fit] /NewWindow true /T << /R /C /N "
                                + str(key)
                                + " >> >>";
            else {
                int appearance =
                        pdf.out.stream(
                                "/Type /XObject /Subtype /Form /BBox [0 0 "
                                        + n(w)
                                        + " "
                                        + n(h)
                                        + "] /Resources << >>",
                                new byte[0],
                                false);
                body =
                        "/Subtype /FileAttachment /FS "
                                + ref(file)
                                + " /Contents "
                                + str(key)
                                + " /Name /Paperclip /AP << /N "
                                + ref(appearance)
                                + " >>";
            }
        } else {
            if (action.startsWith("page:")) key = "@" + key;
            else if (key.startsWith("@"))
                throw new IllegalArgumentException("Reserved anchor prefix");
            pdf.jumps.add(key);
            body += "/A << /S /GoTo /D " + str(key) + " >>";
        }
        int id =
                pdf.out.object(
                        "<< /Type /Annot /Rect ["
                                + point(x, y + h)
                                + " "
                                + point(x + w, y)
                                + "] "
                                + body
                                + " >>");
        annots.append(ref(id)).append(' ');
    }

    void image(BufferedImage image, double x, double y, double w, double h) {
        int id = pdf.images.computeIfAbsent(image, this::embed);
        images.add(id);
        ops.append(
                "q " + n(w) + " 0 0 " + n(h) + " " + point(x, y + h) + " cm /I" + id + " Do Q\n");
    }

    void vector(Svg svg, double x, double y, double w, double h) {
        int id = pdf.vectors.computeIfAbsent(svg, asset -> new SvgPdf(this, asset).write(asset));
        images.add(id);
        ops.append(
                "q "
                        + SvgPdf.number(w / svg.width)
                        + " 0 0 "
                        + SvgPdf.number(-h / svg.height)
                        + " "
                        + point(x, y)
                        + " cm /I"
                        + id
                        + " Do Q\n");
    }

    int embed(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight(), len = Math.multiplyExact(w, h);
        byte[] rgb = new byte[Math.multiplyExact(len, 3)],
                alpha = img.getColorModel().hasAlpha() ? new byte[len] : null;
        int[] row = new int[w];
        boolean transparent = false;
        for (int y = 0; y < h; y++) {
            img.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = row[x];
                if (alpha != null) {
                    alpha[i] = (byte) (c >>> 24);
                    transparent |= alpha[i] != -1;
                }
                rgb[i * 3] = (byte) (c >> 16);
                rgb[i * 3 + 1] = (byte) (c >> 8);
                rgb[i * 3 + 2] = (byte) c;
            }
        }
        String dict =
                "/Type /XObject /Subtype /Image /Width "
                        + w
                        + " /Height "
                        + h
                        + " /BitsPerComponent 8 ";
        String mask =
                transparent
                        ? " /SMask "
                                + ref(pdf.out.stream(dict + "/ColorSpace /DeviceGray", alpha, true))
                        : "";
        return pdf.out.stream(dict + "/ColorSpace /DeviceRGB" + mask, rgb, true);
    }
}
