package io.github.docweavekit.pdf;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Base64;

/** Legacy slot numbers. Built-in faces use OFL glyphs, not the Microsoft font files. */
public final class Wingdings {
    private Wingdings() {}
    private static final String[] NAMES={"Wingdings","Wingdings 2","Wingdings 3"};
    private static final String[] FILES={"wingding.ttf","wingdng2.ttf","wingdng3.ttf"};

    public static String family(int set) {
        if (set<1 || set>3) throw new IllegalArgumentException("Symbol set must be 1, 2 or 3");
        return NAMES[set-1];
    }

    static int set(String family) {
        for (int i=0;i<NAMES.length;i++) if (NAMES[i].equalsIgnoreCase(family)) return i+1;
        return 0;
    }

    public static String code(int slot) {
        if (slot>=0xf020 && slot<=0xf0ff) slot-=0xf000;
        if (slot<32 || slot>255) throw new IllegalArgumentException("Symbol slot outside 32..255");
        return String.valueOf((char)(0xf000+slot));
    }

    public static Blocks.Text symbol(int set,int slot) {
        return Blocks.text(code(slot)).style(PdfStyle.style().font(family(set)));
    }
    public static Blocks.Text rightArrow() { return symbol(1,0xd8); }

    private static InputStream resource(String file) {
        return Wingdings.class.getResourceAsStream("/pdfweave/"+file);
    }

    static byte[] data(int set, Path directory) throws IOException {
        String file=FILES[set-1];
        if (directory!=null) {
            Path path=directory.resolve(file);
            if (!Files.exists(path)) {
                try (DirectoryStream<Path> entries=Files.newDirectoryStream(directory)) {
                    for (Path entry:entries)
                        if (file.equalsIgnoreCase(entry.getFileName().toString())) return Files.readAllBytes(entry);
                }
            }
            return Files.readAllBytes(path);
        }
        InputStream source=resource(file);
        if (source==null) {
            InputStream bundled=resource("PdfWeaveSymbols"+set+".ttf.b64");
            if (bundled==null) throw new IOException("Missing PdfWeave symbol resources for "+family(set));
            source=Base64.getMimeDecoder().wrap(bundled);
        }
        try (InputStream in=source; ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[8192];
            for (int n;(n=in.read(buffer))!=-1;) bytes.write(buffer,0,n);
            return bytes.toByteArray();
        }
    }

    private static final class Mapping {
        static final int[][] TABLE=load();
        private static int[][] load() {
            int[][] values=new int[3][256];
            try (InputStream in=resource("mapping.txt")) {
                if (in==null) throw new IOException("Missing pdfweave/mapping.txt");
                BufferedReader r=new BufferedReader(new InputStreamReader(in,StandardCharsets.US_ASCII));
                for (int[] row:values) {
                    String[] fields=r.readLine().split(" ");
                    for (int i=0;i<fields.length;i++) row[32+i]=Integer.parseInt(fields[i],16);
                }
                return values;
            } catch (IOException ex) { throw new UncheckedIOException(ex); }
        }
    }
    static int unicode(int set,int cp) {
        int target=Mapping.TABLE[set-1][cp&255];
        return target==0 ? cp : target;
    }
}
