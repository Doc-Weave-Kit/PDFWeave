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

    private Path stage, destination;
    private java.util.function.Consumer<PdfStats> progress;
    private long last;
    final long started = System.nanoTime();
    long components, layoutNanos, paintNanos, writeNanos;
    boolean debug;
    private String phase = "rendering";

    public static PdfWeave open(Path file) throws IOException {
        Path target = file.toAbsolutePath();
        Path temp = Files.createTempFile(target.getParent(), ".pdfweave-", ".part");
        try {
            OutputStream stream = new BufferedOutputStream(Files.newOutputStream(temp));
            try {
                PdfWeave pdf = new PdfWeave(stream,true);
                pdf.stage = temp;
                pdf.destination = target;
                return pdf;
            } catch (RuntimeException | Error failure) {
                try { stream.close(); } catch (IOException e) { failure.addSuppressed(e); }
                throw failure;
            }
        } catch (IOException | RuntimeException | Error failure) {
            try { Files.deleteIfExists(temp); } catch (IOException e) { failure.addSuppressed(e); }
            throw failure;
        }
    }

    @FunctionalInterface public interface Report { void render(PdfWeave pdf) throws IOException; }

    /** The callback's entire lifetime participates in publication. */
    public static PdfStats write(Path file, Report report) throws IOException {
        PdfWeave pdf = open(file);
        try (PdfWeave document = pdf) {
            try { report.render(document); }
            catch (IOException | RuntimeException | Error failure) {
                document.failed = true;
                throw failure;
            }
        }
        return pdf.stats();
    }

    public PdfWeave cancellationCheck(Runnable check) {
        check();
        Runnable action = Objects.requireNonNull(check);
        out.check = () -> {
            try { action.run(); }
            catch (RuntimeException | Error ex) { failed = true; throw ex; }
        };
        out.checkpoint();
        return this;
    }

    public PdfWeave progress(java.util.function.Consumer<PdfStats> listener) {
        check();
        progress = Objects.requireNonNull(listener);
        return this;
    }
    public PdfStats stats() { return new PdfStats(this,failed ? "aborted" : phase); }
    public PdfWeave debug(boolean enabled) { debug = enabled; return this; }
    public void abort() { failed = true; }

    public static PdfWeave open(OutputStream stream) {
        return new PdfWeave(stream, false);
    }

    private PdfWeave(OutputStream stream, boolean own) {
        owned = own ? stream : null;
        out = new PdfOutput(stream);
        tree = out.reserve();
        fonts = new Fonts(out);
        styles.add(Theme.theme().role("bold", PdfStyle.style().bold(true))
                .role("link", PdfStyle.style().color("#006eab")));
        info.put("Producer", "PdfWeave");
    }

    private void check() {
        if (closed || failed) throw new IllegalStateException("Document unavailable");
    }

    public PdfWeave property(String key, String value) {
        check();
        if (key == null || value == null || !key.matches("[A-Za-z][A-Za-z0-9_-]{0,79}")) {
            failed = true;
            throw new IllegalArgumentException("Invalid metadata");
        }
        info.put(key, Objects.requireNonNull(value));
        return this;
    }

    public PdfWeave theme(Theme theme) {
        check();
        styles.add(theme);
        return this;
    }

    public PdfWeave font(String alias, Path file) throws IOException {
        return font(alias, file, 0);
    }

    public PdfWeave font(String alias, Path file, int faceIndex) throws IOException {
        check();
        out.checkpoint();
        try { fonts.register(alias, file, faceIndex); }
        catch (IOException | RuntimeException | Error e) { failed = true; throw e; }
        out.checkpoint();
        return this;
    }

    public PdfWeave attach(Path path) throws IOException {
        check();
        try (InputStream input = Files.newInputStream(path)) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] buffer = new byte[32768];
            for (int n; (n=input.read(buffer)) != -1;) {
                out.checkpoint();
                data.write(buffer,0,n);
            }
            return attach(path.getFileName().toString(), data.toByteArray());
        } catch (IOException | RuntimeException | Error e) {
            failed = true;
            throw e;
        }
    }

    public PdfWeave attach(String filename, byte[] data) {
        check();
        try { return embedFile(filename,data); }
        catch (RuntimeException | Error e) { failed = true; throw e; }
    }

    private PdfWeave embedFile(String filename, byte[] data) {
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
            out.checkpoint();
            long start = System.nanoTime(), previous = paintNanos+writeNanos;
            Flow f = new Flow(this, page);
            for (Component item : page.body) {
                out.checkpoint();
                components++;
                item.render().flow(f);
            }
            f.emit();
            layoutNanos += System.nanoTime()-start-(paintNanos+writeNanos-previous);
            return this;
        } catch (RuntimeException | Error ex) {
            failed = true;
            throw ex;
        }
    }

    public int pageCount() {
        return pages.size();
    }

    void emit(Canvas c, double w, String name) {
        long start = System.nanoTime();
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
        writeNanos += System.nanoTime()-start;
        if (progress != null && (pages.size() == 1 || System.nanoTime()-last >= 100000000L)) {
            last = System.nanoTime();
            progress.accept(stats());
        }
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
        for (int id : pages) { out.checkpoint(); kids.append(ref(id)).append(' '); }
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
        try {
            try (OutputStream ignored = owned) {
                if (!failed) {
                    phase = "finalizing";
                    if (progress != null) progress.accept(stats());
                    out.checkpoint();
                    long start = System.nanoTime();
                    finish();
                    writeNanos += System.nanoTime()-start;
                }
            }
            if (failed) {
                if (stage != null) Files.deleteIfExists(stage);
                return;
            }
            out.checkpoint();
            if (stage != null) {
                try {
                    Files.move(stage,destination,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException | FileAlreadyExistsException ex) {
                    Files.move(stage,destination,StandardCopyOption.REPLACE_EXISTING);
                }
            }
            phase = "completed";
        } catch (IOException | RuntimeException | Error failure) {
            failed = true;
            if (stage != null) {
                try { Files.deleteIfExists(stage); } catch (IOException e) { failure.addSuppressed(e); }
            }
            throw failure;
        }
    }
}
