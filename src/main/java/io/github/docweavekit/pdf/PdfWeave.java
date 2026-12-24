package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.PdfOutput.*;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** One document per instance. Closing writes resources, destinations and the xref. */
public final class PdfWeave implements AutoCloseable {
    final Navigation navigation=new Navigation(this);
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
    private boolean closed, failed, embedding;

    private Path stage, destination;
    private java.util.function.Consumer<PdfStats> progress;
    private long last;
    final long started = System.nanoTime();
    long components, layoutNanos, paintNanos, writeNanos;
    public enum Debug {
        BOUNDS, PADDING, BASELINE, FONT, FONT_SIZE, WEIGHT, DIMENSIONS, COORDINATES,
        IDS, OVERFLOW, BREAKS, CELLS
    }
    final EnumSet<Debug> marks = EnumSet.noneOf(Debug.class);
    LayoutTrace trace;
    private final Map<String,Blocks.Picture> pictures = new HashMap<>();
    @FunctionalInterface public interface PictureSource { Blocks.Picture load() throws IOException; }

    /** A new unstyled view of the first resource registered under this document-local key. */
    public Blocks.Picture picture(String key,PictureSource source) throws IOException {
        check();
        Objects.requireNonNull(key);
        Blocks.Picture shared = pictures.get(key);
        if (shared == null) {
            try {
                shared = Objects.requireNonNull(source.load()).view();
                pictures.put(key,shared);
            } catch (IOException | RuntimeException | Error e) { failed=true; throw e; }
        }
        return shared.view();
    }
    int clipping;
    Remeasure active;
    Blocks.Block<?> render(Component component) {
        return active == null || component instanceof Blocks.Block ? component.render() : active.once(component::render);
    }
    <T> Iterable<T> items(Iterable<T> items) {
        return active == null ? items : () -> active.iterator(items);
    }

    final Map<String,Integer> shadows=new LinkedHashMap<>(128,.75f,true);
    final Map<Double,Integer> opacities=new HashMap<>();
    final Map<String,Integer> gradients=new LinkedHashMap<>();
    Flow measuring;
    double atomicLimit = 14400;
    private long layoutStart, previousWork;
    private boolean layingOut;

    long currentLayoutNanos() {
        return layoutNanos + (layingOut ? Math.max(0, System.nanoTime() - layoutStart
                - (paintNanos + writeNanos - previousWork)) : 0);
    }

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
    public PdfWeave debug(boolean enabled) {
        return enabled ? debug(Debug.BOUNDS,Debug.PADDING,Debug.BASELINE,Debug.IDS) : debug();
    }

    public PdfWeave debug(Debug... flags) {
        check();
        marks.clear();
        Collections.addAll(marks,flags);
        return this;
    }

    public PdfWeave debugLayout(Path path) { return debugLayout(path,10000); }
    public PdfWeave debugLayout(Path path,int limit) {
        check();
        Path absolute = path.toAbsolutePath().normalize();
        if (trace!=null || pageCount()!=0 || layingOut || (destination!=null &&
                absolute.equals(destination.normalize())) || absolute.equals(stage))
            throw new IllegalArgumentException("Choose a separate layout path before rendering");
        trace=new LayoutTrace(absolute,limit);
        return this;
    }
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
        if (closed || failed || embedding) throw new IllegalStateException("Document unavailable");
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

    /** Use privately licensed originals in this directory, opened only on first use. */
    public PdfWeave wingdings(Path directory) {
        check();
        for (String alias:fonts.faces.keySet()) if (Wingdings.set(alias)!=0)
            throw new IllegalStateException("Set the symbol directory before using Wingdings");
        fonts.symbolDirectory=Objects.requireNonNull(directory);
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

    @FunctionalInterface
    public interface Attachment {
        void write(OutputStream output) throws IOException;
    }

    public PdfWeave attach(Path path) throws IOException {
        check();
        try (InputStream input = Files.newInputStream(path)) {
            return attach(path.getFileName().toString(), input);
        } catch (IOException | RuntimeException | Error e) {
            failed = true;
            throw e;
        }
    }

    /** Reads to EOF without closing the caller's input. */
    public PdfWeave attach(String filename, InputStream input) throws IOException {
        return attach(filename, output -> {
            byte[] buffer = new byte[32768];
            while (true) {
                out.checkpoint();
                int n = input.read(buffer);
                if (n < 0) break;
                output.write(buffer,0,n);
            }
        });
    }

    public PdfWeave attach(String filename, byte[] data) {
        try { return attach(filename, output -> output.write(data)); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** The producer may close its scoped stream, but cannot re-enter the PDF writer. */
    public PdfWeave attach(String filename, Attachment source) throws IOException {
        check();
        embedding = true;
        long start = System.nanoTime();
        try {
            if (filename.trim().isEmpty() || filename.contains("/") || filename.contains("\\")
                    || files.containsKey(filename))
                throw new IllegalArgumentException("Invalid or duplicate filename");
            int id = out.attachment(Objects.requireNonNull(source));
            registerFile(filename, id);
            return this;
        } catch (IOException | RuntimeException | Error e) {
            failed = true;
            throw e;
        } finally {
            embedding = false;
            writeNanos += System.nanoTime()-start;
        }
    }

    private void registerFile(String filename, int id) {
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
    }

    PageStyle defaults = PageStyle.pageStyle();

    /** Set defaults for subsequent sections. Each section resolves its own overrides. */
    public PdfWeave pageStyle(PageStyle value) {
        check();
        defaults = Objects.requireNonNull(value);
        return this;
    }

    public PdfWeave page(Page page) {
        check();
        try {
            out.checkpoint();
            layoutStart = System.nanoTime();
            previousWork = paintNanos + writeNanos;
            layingOut = true;
            try {
                Flow f = new Flow(this, page);
                f.render(page.body);
                f.finish();
                return this;
            } finally {
                layoutNanos = currentLayoutNanos();
                layingOut = false;
                atomicLimit = 14400;
            }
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
        fonts.painted.addAll(c.fonts);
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
                                + (c.states.isEmpty() ? "" : " >> /ExtGState << "+resources(c.states,"G"))
                                + (c.shadings.isEmpty() ? "" : " >> /Shading << "+resources(c.shadings,"S"))
                                + " >> >> /Annots ["
                                + c.annots
                                + "] >>");
        pages.add(page);
        navigation.commit(page);
        writeNanos += System.nanoTime()-start;
        if (progress != null && (pages.size() == 1 || System.nanoTime()-last >= 100000000L)) {
            last = System.nanoTime();
            progress.accept(stats());
        }
        if (name != null && name.startsWith("@"))
            throw new IllegalArgumentException("Reserved anchor prefix");
        if (name != null) addAnchor(name, page);
    }

    void addAnchor(String key, int page) {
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
                    (k,v)->names.append(str(k)).append(" [").append(ref(v)).append(navigation.positions.containsKey(k)
                            ? " /FitH "+n(navigation.positions.get(k))+"] " : " /Fit] "));
            names.append("] >> ");
        }
        String outline=navigation.finish();
        int root =
                out.object(
                        "<< /Type /Catalog /Pages " + ref(tree) + outline+" /Names << " + names + ">> >>");
        StringBuilder fields = new StringBuilder();
        info.forEach((k, v) -> fields.append('/').append(k).append(' ').append(str(v)).append(' '));
        out.finish(root, out.object("<< " + fields + ">>"));
    }

    @Override
    public void close() throws IOException {
        if (embedding) throw new IllegalStateException("Cannot close inside an attachment");
        if (closed) return;
        closed = true;
        pictures.clear();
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
            if (trace != null) trace.save(out);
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
