package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.PdfOutput.*;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.*;
import java.awt.geom.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;

final class Fonts {
    final Map<String, Face> faces = new LinkedHashMap<>();
    final PdfOutput out;
    Path symbolDirectory;
    final Set<Integer> painted = new HashSet<>();
    // Each document owns its registered faces and variant lookups.
    private final Map<String,GlyphSource> chains = new HashMap<>();

    Fonts(PdfOutput out) {
        this.out = out;
        for (String family:new String[]{"Helvetica","Courier"})
            for (String variant : new String[] {"", "-Bold", "-Oblique", "-BoldOblique"})
                faces.put(family+variant,new Face(family+variant,null,null));
    }

    void register(String alias, Path path, int index) throws IOException {
        if (alias.trim().isEmpty() || alias.indexOf(',') >= 0 || faces.containsKey(alias))
            throw new IllegalArgumentException("Invalid or duplicate font " + alias);
        register(alias,extract(Files.readAllBytes(path), index));
    }

    private void register(String alias,byte[] data) throws IOException {
        try {
            Font font =
                    Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(data))
                            .deriveFont(1000f);
            Face face = new Face(
                            font.getPSName().replaceAll("[^a-zA-Z0-9_-]", "_"),
                            font,
                            ByteBuffer.wrap(data).getInt() == 0x4f54544f ? null : data);
            face.symbolSet=Wingdings.set(alias);
            faces.put(alias,face);
            chains.clear();
        } catch (FontFormatException e) {
            throw new IOException("Invalid font: " + alias, e);
        }
    }

    // TTC table offsets are absolute. Rebuild a standalone sfnt including checksumAdjustment.
    static byte[] extract(byte[] b, int index) throws IOException {
        ByteBuffer src = ByteBuffer.wrap(b);
        if (b.length < 12 || index < 0) throw new IOException("Invalid font or index");
        if (src.getInt(0) != 0x74746366) {
            if (index != 0) throw new IOException("Not a font collection");
            return b;
        }
        if (index >= src.getInt(8) || 16L + 4L * index > b.length)
            throw new IOException("Missing collection face " + index);
        int off = src.getInt(12 + 4 * index);
        if (off < 0 || off > b.length - 12) throw new IOException("Bad face");
        int count = src.getShort(off + 4) & 65535, header = 12 + 16 * count;
        long length = header;
        if (header > b.length - off) throw new IOException("Bad table directory");
        for (int i = 0; i < count; i++) {
            int p = off + 12 + 16 * i, start = src.getInt(p + 8), size = src.getInt(p + 12);
            if (start < 0 || size < 0 || start > b.length - size)
                throw new IOException("Invalid table");
            length += (size + 3L) & ~3L;
        }
        if (length > 256L * 1024 * 1024) throw new IOException("Font too large");
        ByteBuffer dst = ByteBuffer.allocate((int) length);
        dst.put(b, off, header);
        int head = -1;
        for (int i = 0; i < count; i++) {
            int p = 12 + 16 * i, size = dst.getInt(p + 12);
            if (dst.getInt(p) == 0x68656164) head = dst.position();
            int start = dst.getInt(p + 8);
            dst.putInt(p + 8, dst.position());
            dst.put(b, start, size);
            while (dst.position() % 4 != 0) dst.put((byte) 0);
        }
        if (head < 0 || head > length - 12) throw new IOException("No head table");
        dst.putInt(head + 8, 0);
        int sum = 0;
        for (int i = 0; i < length; i += 4) sum += dst.getInt(i);
        dst.putInt(head + 8, 0xb1b0afba - sum);
        return dst.array();
    }

    Face get(String name, boolean bold, boolean italic) {
        String key = name;
        if (bold || italic) {
            String variant = name + "-" + (bold ? "Bold" : "") + (italic ? "Oblique" : "");
            if (faces.containsKey(variant)) key = variant;
        }
        int set=Wingdings.set(key);
        if (set!=0) {
            key=Wingdings.family(set);
            if (!faces.containsKey(key)) {
                try { register(key,Wingdings.data(set,symbolDirectory)); }
                catch(IOException e) { throw new UncheckedIOException("Unable to load "+key,e); }
            }
        }
        Face face = faces.get(key);
        if (face == null) throw new IllegalArgumentException("Unknown font " + key);
        return face;
    }

    interface GlyphSource {
        Glyph glyph(int cp, PdfOutput output);
    }

    GlyphSource resolve(String names, boolean bold, boolean italic) {
        if (names.indexOf(',') < 0) return get(names, bold, italic);
        String key = (bold ? "b" : "-") + (italic ? "i" : "-") + names;
        GlyphSource existing = chains.get(key);
        if (existing != null) return existing;
        String[] aliases = names.split(",");
        Face[] choices = new Face[aliases.length];
        for (int i = 0; i < aliases.length; i++)
            choices[i] = get(aliases[i].trim(), bold, italic);
        Map<Integer,Glyph> resolved = new HashMap<>();
        GlyphSource chain = (cp, output) -> {
            Glyph hit = resolved.get(cp);
            if (hit!=null) return hit;
            for (Face face : choices) {
                if (face.covers(cp)) {
                    Glyph glyph=face.glyph(cp,output);
                    if (resolved.size()>=4096) resolved.clear();
                    resolved.put(cp,glyph);
                    return glyph;
                }
            }
            throw new IllegalArgumentException(names + " lack U+" + Integer.toHexString(cp));
        };
        if (chains.size()>=256) chains.clear();
        chains.put(key,chain);
        return chain;
    }

    void finish() {
        for (Face f : faces.values()) for (Subset s : f.parts) {
            if (painted.contains(s.id)) s.write(out, f);
            else out.object(s.id,"null"); // Reserved during measurement, never referenced on a page.
        }
    }

    static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    static final Charset WIN = Charset.forName("windows-1252");

    static final class Face implements GlyphSource {
        final String name;
        final Font font;
        final LineMetrics metrics;
        final byte[] ttf;
        final Map<Integer, Glyph> used = new HashMap<>();
        final List<Subset> parts = new ArrayList<>();

        Face(String name, Font font, byte[] ttf) {
            this.name = name;
            this.font = font;
            metrics=font==null ? null : font.getLineMetrics("Hg",FRC);
            this.ttf = ttf;
        }

        private final CharsetEncoder encoder = WIN.newEncoder();

        int symbolSet;
        private int mapped(int cp) {
            if (symbolSet==0 || !(cp>=32 && cp<=255 || cp>=0xf020 && cp<=0xf0ff)) return cp;
            int slot=cp & 255;
            return font.canDisplay(0xf000+slot) ? 0xf000+slot : slot;
        }

        boolean covers(int cp) {
            cp=mapped(cp);
            if (used.containsKey(cp)) return true;
            if (font != null) return font.canDisplay(cp);
            return cp >= 32 && cp < 127 || cp >= 160 && cp <= 255
                    || cp > 255 && cp <= Character.MAX_VALUE && encoder.canEncode((char)cp);
        }

        @Override public Glyph glyph(int cp, PdfOutput out) {
            cp=mapped(cp);
            Glyph g = used.get(cp);
            if (g != null) return g;
            String s = new String(Character.toChars(cp));
            int width, code, gid = 0;
            if (font == null) {
                if (!encoder.canEncode(s))
                    throw new IllegalArgumentException("Register a font for U+"+Integer.toHexString(cp)+" " + s);
                code = s.getBytes(WIN)[0] & 255;
                if (code < 32 || code == 127)
                    throw new IllegalArgumentException("Unsupported control character");
                width = name.startsWith("Courier") ? 600 : standardWidth(code, name.contains("Bold"));
            } else {
                if (!font.canDisplay(cp))
                    throw new IllegalArgumentException(
                            name + " lacks U+" + Integer.toHexString(cp));
                GlyphVector v = font.createGlyphVector(FRC, s);
                gid = v.getGlyphCode(0);
                width = Math.round(v.getGlyphMetrics(0).getAdvanceX());
                code = 0;
            }
            int limit = ttf == null ? 255 : 65535;
            if (parts.isEmpty() || parts.get(parts.size() - 1).glyphs.size() == limit)
                parts.add(new Subset(out.reserve()));
            Subset part = parts.get(parts.size() - 1);
            g =
                    new Glyph(
                            metrics,part.id,
                            symbolSet==0 ? cp : Wingdings.unicode(symbolSet,cp),
                            code == 0 ? part.glyphs.size() + 1 : code,
                            gid,
                            width,
                            ttf != null);
            used.put(cp, g);
            part.glyphs.add(g);
            return g;
        }
    }

    static final class Glyph {
        final int id, cp, width, gid;
        final String encoded;

        final LineMetrics metrics;
        Glyph(LineMetrics metrics,int id, int cp, int code, int gid, int width, boolean wide) {
            this.metrics=metrics;
            this.id = id;
            this.cp = cp;
            this.width = width;
            this.gid = gid;
            encoded = Integer.toHexString((wide ? 65536 : 256) + code).substring(1);
        }
    }

    static final class Subset {
        final int id;
        final List<Glyph> glyphs = new ArrayList<>();

        Subset(int id) {
            this.id = id;
        }

        void write(PdfOutput out, Face f) {
            if (f.font == null) {
                out.object(
                        id,
                        "<< /Type /Font /Subtype /Type1 /BaseFont /"
                                + f.name
                                + " /Encoding /WinAnsiEncoding >>");
                return;
            }
            boolean wide = f.ttf != null;
            StringBuilder cm =
                    new StringBuilder(
                            "/CIDInit /ProcSet findresource begin\n"
                                + "12 dict begin\n"
                                + "begincmap\n"
                                + "/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement"
                                + " 0 >> def\n"
                                + "/CMapName /PW"
                                    + id
                                    + " def\n/CMapType 2 def\n1 begincodespacerange\n"
                                    + (wide ? "<0000> <FFFF>" : "<00> <FF>")
                                    + "\nendcodespacerange\n");
            StringBuilder widths = new StringBuilder();
            ByteBuffer map = ByteBuffer.allocate(2 * (glyphs.size() + 1));
            map.putShort((short) 0);
            for (int j = 0; j < glyphs.size(); j++) {
                out.checkpoint();
                Glyph g = glyphs.get(j);
                widths.append(g.width).append(' ');
                map.putShort((short) g.gid);
                if (j % 100 == 0)
                    cm.append(Math.min(100, glyphs.size() - j)).append(" beginbfchar\n");
                cm.append("<")
                        .append(g.encoded)
                        .append("> <")
                        .append(
                                hex(
                                        new String(Character.toChars(g.cp))
                                                .getBytes(StandardCharsets.UTF_16BE)))
                        .append(">\n");
                if (j % 100 == 99 || j == glyphs.size() - 1) cm.append("endbfchar\n");
            }
            cm.append("endcmap\nCMapName currentdict /CMap defineresource pop\nend end\n");
            String base =
                    "<< /Type /Font /ToUnicode " + ref(out.stream("", bytes(cm.toString()), true));
            Rectangle2D bounds = f.font.getMaxCharBounds(FRC);
            String bbox = "[-2000 -2000 " + n(Math.max(4000, bounds.getWidth())) + " 4000]";
            if (wide) {
                int data = out.stream("/Length1 " + f.ttf.length, f.ttf, true);
                int desc =
                        out.object(
                                "<< /Type /FontDescriptor /FontName /"
                                        + f.name
                                        + " /Flags 4 /FontBBox "
                                        + bbox
                                        + " /ItalicAngle 0 /Ascent "
                                        + n(-bounds.getMinY())
                                        + " /Descent "
                                        + n(-bounds.getMaxY())
                                        + " /CapHeight 700 /StemV 80 /FontFile2 "
                                        + ref(data)
                                        + " >>");
                int cid =
                        out.object(
                                "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /"
                                        + f.name
                                        + " /CIDSystemInfo << /Registry (Adobe) /Ordering"
                                        + " (Identity) /Supplement 0 >> /FontDescriptor "
                                        + ref(desc)
                                        + " /CIDToGIDMap "
                                        + ref(out.stream("", map.array(), true))
                                        + " /W [1 ["
                                        + widths
                                        + "]] >>");
                out.object(
                        id,
                        base
                                + " /Subtype /Type0 /BaseFont /"
                                + f.name
                                + " /Encoding /Identity-H /DescendantFonts ["
                                + ref(cid)
                                + "] >>");
            } else {
                StringBuilder procs = new StringBuilder(), diff = new StringBuilder();
                for (Glyph g : glyphs) {
                    String key = "/g" + g.encoded;
                    diff.append(key);
                    procs.append(key)
                            .append(" ")
                            .append(ref(out.stream("", bytes(outline(f.font, g)), true)));
                }
                out.object(
                        id,
                        base
                                + " /Subtype /Type3 /FontBBox "
                                + bbox
                                + " /FontMatrix [0.001 0 0 0.001 0 0] /CharProcs <<"
                                + procs
                                + ">> /Resources <<>> /Encoding << /Type /Encoding /Differences [1 "
                                + diff
                                + "] >> /FirstChar 1 /LastChar "
                                + glyphs.size()
                                + " /Widths ["
                                + widths
                                + "] >>");
            }
        }
    }

    // CFF outlines are painted in native PDF coordinates, with a searchable Unicode map.
    static String outline(Font font, Glyph g) {
        PathIterator it =
                font.createGlyphVector(FRC, new int[] {g.gid})
                        .getOutline()
                        .getPathIterator(AffineTransform.getScaleInstance(1, -1), 0.45);
        StringBuilder path = new StringBuilder(g.width + " 0 d0\n");
        double[] p = new double[6];
        while (!it.isDone()) {
            int k = it.currentSegment(p);
            if (k == PathIterator.SEG_CLOSE) path.append("h\n");
            else path.append(n(p[0])).append(' ').append(n(p[1])).append(k == 0 ? " m\n" : " l\n");
            it.next();
        }
        return path.append("f\n").toString();
    }

    private static final int[] NORMAL = {
        278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278, 556, 556,
        556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556, 1015, 667, 667, 722,
        722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778, 667, 778, 722, 667, 611, 722,
        667, 944, 667, 667, 611, 278, 278, 278, 469, 556, 333, 556, 556, 500, 556, 556, 278, 556,
        556, 222, 222, 500, 222, 833, 556, 556, 556, 556, 333, 500, 278, 556, 500, 722, 500, 500,
        500, 334, 260, 334, 584
    };
    private static final int[] BOLD = {
        278, 333, 474, 556, 556, 889, 722, 238, 333, 333, 389, 584, 278, 333, 278, 278, 556, 556,
        556, 556, 556, 556, 556, 556, 556, 556, 333, 333, 584, 584, 584, 611, 975, 722, 722, 722,
        722, 667, 611, 778, 722, 278, 556, 722, 611, 833, 722, 778, 667, 778, 722, 667, 611, 722,
        667, 944, 667, 667, 611, 333, 278, 333, 584, 556, 333, 556, 611, 556, 611, 556, 333, 611,
        611, 278, 278, 556, 278, 889, 611, 611, 611, 611, 389, 556, 333, 611, 556, 778, 556, 556,
        500, 389, 280, 389, 584
    };
    private static final int[] NORMAL_HIGH = {
        556, 350, 222, 556, 333, 1000, 556, 556, 333, 1000, 667, 333, 1000, 350, 611, 350,
        350, 222, 222, 333, 333, 350, 556, 1000, 333, 1000, 500, 333, 944, 350, 500, 667,
        278, 333, 556, 556, 556, 556, 260, 556, 333, 737, 370, 556, 584, 333, 737, 333,
        400, 584, 333, 333, 333, 556, 537, 278, 333, 333, 365, 556, 834, 834, 834, 611,
        667, 667, 667, 667, 667, 667, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278,
        722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
        556, 556, 556, 556, 556, 556, 889, 500, 556, 556, 556, 556, 278, 278, 278, 278,
        556, 556, 556, 556, 556, 556, 556, 584, 611, 556, 556, 556, 556, 500, 556, 500
    };
    private static final int[] BOLD_HIGH = {
        556, 350, 278, 556, 500, 1000, 556, 556, 333, 1000, 667, 333, 1000, 350, 611, 350,
        350, 278, 278, 500, 500, 350, 556, 1000, 333, 1000, 556, 333, 944, 350, 500, 667,
        278, 333, 556, 556, 556, 556, 280, 556, 333, 737, 370, 556, 584, 333, 737, 333,
        400, 584, 333, 333, 333, 611, 556, 278, 333, 333, 365, 556, 834, 834, 834, 611,
        722, 722, 722, 722, 722, 722, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278,
        722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
        556, 556, 556, 556, 556, 556, 889, 556, 556, 556, 556, 556, 278, 278, 278, 278,
        611, 611, 611, 611, 611, 611, 611, 584, 611, 611, 611, 611, 611, 556, 611, 556
    };

    static int standardWidth(int c, boolean bold) {
        if (c >= 32 && c <= 126) return (bold ? BOLD : NORMAL)[c - 32];
        return (bold ? BOLD_HIGH : NORMAL_HIGH)[c - 128];
    }
}
