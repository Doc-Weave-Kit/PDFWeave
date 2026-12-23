package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.PdfOutput.*;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** One document per instance. Closing writes resources, destinations and the xref. */
public final class PdfWeave implements AutoCloseable {
    final PdfOutput out;
    final Styles styles = new Styles();
    final Fonts fonts;
    final List<Integer> pages = new ArrayList<>();
    final Map<String, Integer> files = new TreeMap<>();
    final Map<String, Integer> anchors = new TreeMap<>();
    final Set<String> jumps = new LinkedHashSet<>();
    final Map<Svg, Integer> vectors = new WeakHashMap<>();
    final Map<BufferedImage, Integer> images = new WeakHashMap<>();
    private final Map<String, String> info = new LinkedHashMap<>();
    private final OutputStream owned;
    private final int tree;
    private boolean closed, failed;

    public static PdfWeave open(Path file) throws IOException {
        OutputStream stream = new BufferedOutputStream(Files.newOutputStream(file));
        try {
            return new PdfWeave(stream, true);
        } catch (RuntimeException ex) {
            stream.close();
            throw ex;
        }
    }

    public static PdfWeave open(OutputStream stream) {
        return new PdfWeave(stream, false);
    }

    private PdfWeave(OutputStream stream, boolean own) {
        owned = own ? stream : null;
        out = new PdfOutput(stream);
        tree = out.reserve();
        fonts = new Fonts(out);
        styles.parse("span.bold { font-weight:bold; } span.link { color:#006eab; }");
        info.put("Producer", "PdfWeave");
    }

    private void check() {
        if (closed || failed) throw new IllegalStateException("Document unavailable");
    }

    public PdfWeave property(String key, String value) {
        check();
        if (!key.matches("[A-Za-z][A-Za-z0-9_-]{0,79}"))
            throw new IllegalArgumentException("Invalid metadata key");
        info.put(key, Objects.requireNonNull(value));
        return this;
    }

    public PdfWeave scss(String source) {
        check();
        styles.parse(source);
        return this;
    }

    public PdfWeave scss(Path file) throws IOException {
        return scss(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
    }

    public PdfWeave font(String alias, Path file) throws IOException {
        return font(alias, file, 0);
    }

    public PdfWeave font(String alias, Path file, int faceIndex) throws IOException {
        check();
        fonts.register(alias, file, faceIndex);
        return this;
    }

    public PdfWeave attach(Path path) throws IOException {
        return attach(path.getFileName().toString(), Files.readAllBytes(path));
    }

    public PdfWeave attach(String filename, byte[] data) {
        check();
        if (filename.trim().isEmpty()
                || filename.contains("/")
                || filename.contains("\\")
                || files.containsKey(filename))
            throw new IllegalArgumentException("Invalid or duplicate filename");
        int id =
                out.stream(
                        "/Type /EmbeddedFile /Params << /Size " + data.length + " >>", data, true);
        files.put(
                filename,
                out.object(
                        "<< /Type /Filespec /F <"
                                + hex(filename.getBytes(StandardCharsets.UTF_8))
                                + "> /UF "
                                + str(filename)
                                + " /EF << /F "
                                + ref(id)
                                + " /UF "
                                + ref(id)
                                + " >> >>"));
        return this;
    }

    public PdfWeave page(Page page) {
        check();
        try {
            Flow f = new Flow(this, page);
            for (Component item : page.body) item.render().flow(f);
            f.emit();
            return this;
        } catch (RuntimeException ex) {
            failed = true;
            throw ex;
        }
    }

    public int pageCount() {
        return pages.size();
    }

    void emit(Canvas c, double w, String name) {
        int contents = out.stream("", bytes(c.ops.toString()), true);
        int page =
                out.object(
                        "<< /Type /Page /Parent "
                                + ref(tree)
                                + " /MediaBox [0 0 "
                                + n(w)
                                + " "
                                + n(c.height)
                                + "] /Contents "
                                + ref(contents)
                                + " /Resources << /Font << "
                                + resources(c.fonts, "F")
                                + " >> /XObject << "
                                + resources(c.images, "I")
                                + " >> >> /Annots ["
                                + c.annots
                                + "] >>");
        pages.add(page);
        if (name != null && name.startsWith("@"))
            throw new IllegalArgumentException("Reserved anchor prefix");
        if (name != null) addAnchor(name, page);
    }

    private void addAnchor(String key, int page) {
        if (key.isEmpty() || anchors.putIfAbsent(key, page) != null)
            throw new IllegalArgumentException("Invalid or duplicate destination " + key);
    }

    private static String resources(Set<Integer> ids, String prefix) {
        StringBuilder b = new StringBuilder();
        for (int id : ids)
            b.append('/').append(prefix).append(id).append(' ').append(ref(id)).append(' ');
        return b.toString();
    }

    private void finish() {
        if (pages.isEmpty()) throw new IllegalStateException("No pages");
        for (String key : jumps) {
            if (key.startsWith("@")) {
                int number = Integer.parseInt(key.substring(1));
                if (number > pages.size())
                    throw new IllegalArgumentException("Missing page " + number);
                anchors.put(key, pages.get(number - 1));
            }
            if (!anchors.containsKey(key))
                throw new IllegalArgumentException("Missing destination " + key);
        }
        fonts.finish();
        StringBuilder kids = new StringBuilder();
        for (int id : pages) kids.append(ref(id)).append(' ');
        out.object(tree, "<< /Type /Pages /Count " + pages.size() + " /Kids [" + kids + "] >>");
        StringBuilder names = new StringBuilder();
        if (!files.isEmpty()) {
            names.append("/EmbeddedFiles << /Names [");
            files.forEach((k, v) -> names.append(str(k)).append(' ').append(ref(v)).append(' '));
            names.append("] >> ");
        }
        if (!anchors.isEmpty()) {
            names.append("/Dests << /Names [");
            anchors.forEach(
                    (k, v) -> names.append(str(k)).append(" [").append(ref(v)).append(" /Fit] "));
            names.append("] >> ");
        }
        int root =
                out.object(
                        "<< /Type /Catalog /Pages " + ref(tree) + " /Names << " + names + ">> >>");
        StringBuilder fields = new StringBuilder();
        info.forEach((k, v) -> fields.append('/').append(k).append(' ').append(str(v)).append(' '));
        out.finish(root, out.object("<< " + fields + ">>"));
    }

    @Override
    public void close() throws IOException {
        if (closed) return;
        closed = true;
        try (OutputStream ignored = owned) {
            if (!failed) finish();
        }
    }
}
