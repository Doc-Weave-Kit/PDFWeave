package io.github.docweavekit.pdf;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Single pass PDF 1.7 object store. Only offsets survive a completed object. */
final class PdfOutput {
    private final OutputStream out;
    private final List<Long> offsets = new ArrayList<>();
    private long pos;
    Runnable check;
    boolean cancelled;
    long size() { return pos; }
    void checkpoint() {
        if (check == null) return;
        try { check.run(); }
        catch (RuntimeException | Error ex) { cancelled = true; throw ex; }
    }

    PdfOutput(OutputStream out) {
        this.out = out;
        offsets.add(0L);
        raw("%PDF-1.7\n%âãÏÓ\n");
    }

    int reserve() {
        offsets.add(-1L);
        return offsets.size() - 1;
    }

    static String ref(int id) {
        return id + " 0 R";
    }

    static String n(double x) {
        if (!Double.isFinite(x) || Math.abs(x) > 1e9)
            throw new IllegalArgumentException("Invalid coordinate: " + x);
        long v = Math.round(x * 1000);
        if (v % 1000 == 0) return Long.toString(v / 1000);
        return (v < 0 ? "-" : "")
                + Math.abs(v / 1000)
                + "."
                + Long.toString(1000 + Math.abs(v % 1000)).substring(1);
    }

    static final char[] HEX = "0123456789ABCDEF".toCharArray();

    static String hex(byte[] data) {
        StringBuilder s = new StringBuilder(data.length * 2);
        for (byte b : data) s.append(HEX[(b >> 4) & 15]).append(HEX[b & 15]);
        return s.toString();
    }

    static String str(String value) {
        return "<FEFF" + hex(value.getBytes(StandardCharsets.UTF_16BE)) + ">";
    }

    static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    private void raw(String s) {
        raw(bytes(s));
    }

    private void raw(byte[] data) {
        write(data,0,data.length);
    }

    private void write(byte[] data, int offset, int length) {
        try {
            for (int i=0; i<length;) {
                checkpoint();
                int len = Math.min(32768,length-i);
                out.write(data,offset+i,len);
                i += len;
                pos += len;
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void begin(int id) {
        if (offsets.set(id, pos) != -1) throw new IllegalStateException("Object already written");
        raw(id + " 0 obj\n");
    }

    void object(int id, String body) {
        begin(id);
        raw(body + "\nendobj\n");
    }

    int object(String body) {
        int id = reserve();
        object(id, body);
        return id;
    }

    private byte[] compress(byte[] data) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        Deflater deflater = new Deflater();
        try {
            DeflaterOutputStream z = new DeflaterOutputStream(b,deflater);
            for (int offset=0; offset<data.length;) {
                checkpoint();
                int count = Math.min(32768,data.length-offset);
                z.write(data,offset,count);
                offset += count;
            }
            z.finish();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally { deflater.end(); }
        return b.toByteArray();
    }

    int stream(String dict,byte[] data,boolean deflate) {
        return stream(reserve(),dict,data,deflate);
    }
    int stream(int id,String dict,byte[] data,boolean deflate) {
        if (deflate) {
            data = compress(data);
            dict += " /Filter /FlateDecode";
        }
        begin(id);
        raw("<< " + dict + " /Length " + data.length + " >>\nstream\n");
        raw(data);
        raw("\nendstream\nendobj\n");
        return id;
    }

    // Both lengths are indirect objects so the output may be a non-seekable HTTP stream.
    int attachment(PdfWeave.Attachment source) throws IOException {
        int id = reserve(), length = reserve(), size = reserve();
        begin(id);
        raw("<< /Type /EmbeddedFile /Filter /FlateDecode /Params << /Size " + ref(size)
                + " >> /Length " + ref(length) + " >>\nstream\n");
        long start = pos;
        Deflater deflater = new Deflater();
        try {
            OutputStream sink = new OutputStream() {
                public void write(int b) { raw(new byte[]{(byte)b}); }
                public void write(byte[] b, int off, int len) { PdfOutput.this.write(b,off,len); }
            };
            DeflaterOutputStream compressed = new DeflaterOutputStream(sink, deflater, 32768);
            class Payload extends OutputStream {
                boolean closed;
                long total;
                final byte[] one = new byte[1];
                public void write(int b) throws IOException {
                    one[0] = (byte)b;
                    write(one,0,1);
                }
                public void write(byte[] b, int off, int len) throws IOException {
                    if (closed) throw new IOException("Attachment stream closed");
                    if (off < 0 || len < 0 || off > b.length-len) throw new IndexOutOfBoundsException();
                    while (len > 0) {
                        checkpoint();
                        int n = Math.min(len,32768);
                        compressed.write(b,off,n);
                        total += n;
                        off += n;
                        len -= n;
                    }
                }
                public void close() { closed = true; }
            }
            Payload payload = new Payload();
            try (Payload stream = payload) { source.write(stream); }
            checkpoint();
            compressed.finish();
            long count = pos-start;
            raw("\nendstream\nendobj\n");
            object(length,Long.toString(count));
            object(size,Long.toString(payload.total));
        } finally {
            deflater.end();
        }
        return id;
    }

    void finish(int root, int info) {
        long start = pos;
        raw("xref\n0 " + offsets.size() + "\n0000000000 65535 f \n");
        for (int i = 1; i < offsets.size(); i++) {
            long v = offsets.get(i);
            if (v < 0 || v >= 10000000000L) throw new IllegalStateException("Invalid xref at " + i);
            raw(Long.toString(v + 10000000000L).substring(1) + " 00000 n \n");
        }
        raw(
                "trailer\n<< /Size "
                        + offsets.size()
                        + " /Root "
                        + ref(root)
                        + " /Info "
                        + ref(info)
                        + " >>\nstartxref\n"
                        + start
                        + "\n%%EOF\n");
        try {
            out.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
