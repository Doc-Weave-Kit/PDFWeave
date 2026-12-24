package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.PdfOutput.n;
import io.github.docweavekit.pdf.Styles.Style;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Optional document-local diagnostic data. No report strings or link destinations. */
final class LayoutTrace {
    private final Path destination;
    private final StringBuilder json=new StringBuilder("{\"units\":\"pt\",\"pages\":[");
    private final Deque<Integer> stack=new ArrayDeque<>();
    private int index;
    private int remaining, skipped;
    private boolean truncated, open;
    LayoutTrace(Path destination,int limit) {
        if (limit<1) throw new IllegalArgumentException("Positive trace limit required");
        this.destination=destination;
        remaining=limit;
    }

    private static String quote(String s) {
        if (s==null) return "null";
        StringBuilder b=new StringBuilder("\"");
        for (int i=0;i<s.length();i++) {
            char ch=s.charAt(i);
            if (ch=='"' || ch=='\\') b.append('\\').append(ch);
            else if (ch<32) b.append(String.format(Locale.ROOT,"\\u%04x",(int)ch));
            else b.append(ch);
        }
        return b.append('"').toString();
    }

    void page(int number,double width,double height,String reason) {
        open=remaining>0;
        if (!open) { truncated=true; return; }
        remaining--;
        if (number>1) json.append(',');
        json.append("{\"page\":").append(number).append(",\"width\":").append(n(width))
            .append(",\"height\":").append(n(height)).append(",\"break\":").append(quote(reason))
            .append(",\"nodes\":[");
        index=0;
    }
    void start(Style s,double x,double y,double width,double height,double content,boolean overflow,String cell) {
        if (remaining==0) { truncated=true; skipped++; return; }
        remaining--;
        if (index>0) json.append(',');
        json.append("{\"index\":").append(++index).append(",\"parent\":").append(stack.peek())
            .append(",\"element\":").append(quote(s.element)).append(",\"label\":").append(quote(s.label))
            .append(",\"contentHeight\":").append(n(content))
            .append(",\"minWidth\":").append(n(s.minWidth)).append(",\"maxWidth\":").append(n(s.maxWidth))
            .append(",\"minHeight\":").append(n(s.min)).append(",\"maxHeight\":").append(n(s.maxHeight))
            .append(",\"fixedHeight\":").append(n(s.fixedHeight))
            .append(",\"cell\":").append(quote(cell)).append(",\"x\":").append(n(x))
            .append(",\"y\":").append(n(y)).append(",\"width\":").append(n(width))
            .append(",\"height\":").append(n(height)).append(",\"font\":").append(quote(s.family))
            .append(",\"size\":").append(n(s.size)).append(",\"bold\":").append(s.bold)
            .append(",\"italic\":").append(s.italic).append(",\"overflow\":").append(overflow).append('}');
        stack.push(index);
    }
    void end() { if (skipped>0) skipped--; else stack.pop(); }
    void endPage() { if (open) json.append("]}"); }

    void save(PdfOutput output) throws IOException {
        Path stage=Files.createTempFile(destination.getParent(),".layout-", ".part");
        try {
            json.append("],\"truncated\":").append(truncated).append("}");
            try (Writer writer=Files.newBufferedWriter(stage,StandardCharsets.UTF_8)) {
                for (int i=0;i<json.length();i+=8192) {
                    output.checkpoint();
                    writer.append(json,i,Math.min(i+8192,json.length()));
                }
            }
            output.checkpoint();
            Files.move(stage,destination,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(stage); }
    }
}
