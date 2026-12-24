package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Checks.check;
import java.awt.Color;
import java.awt.geom.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;

final class GenerationChecks {
    static void run() throws Exception {
        Path dir = Files.createTempDirectory("pdf-cancel-");
        Path dest = dir.resolve("saved.pdf");
        Files.write(dest,new byte[]{4});
        for (int point : new int[]{0,1,2,3}) {
            AtomicBoolean ready = new AtomicBoolean(point==0);
            RuntimeException signal = new IllegalStateException("stop");
            try {
                PdfWeave.write(dest,pdf -> {
                    pdf.cancellationCheck(() -> { if (ready.get()) throw signal; });
                    pdf.progress(stats -> {
                        if (point==2 && stats.phase.equals("finalizing")) ready.set(true);
                    });
                    pdf.page(Page.a4().add(each(Arrays.asList(1,2,3), n -> {
                        if (point==1) ready.set(true);
                        return text("Report #"+n);
                    })));
                    if (point==3) throw signal;
                });
                throw new AssertionError("Missing cancellation");
            } catch (RuntimeException e) { check(e==signal,"original exception"); }
            check(Arrays.equals(Files.readAllBytes(dest),new byte[]{4}),"preserve destination");
            check(dir.toFile().list().length==1,"stage cleaned");
        }
        Drawing[] expired = new Drawing[1];
        PdfStats result = PdfWeave.write(dest,pdf -> pdf.debug(true).page(Page.a4().add(
                canvas(90,d -> {
                    expired[0]=d;
                    d.clip(new Rectangle2D.Double(0,0,d.width,d.height),p ->
                        p.transform(AffineTransform.getTranslateInstance(4,5),q ->
                            q.fill(new Ellipse2D.Double(0,0,18,18),Color.BLUE)));
                    d.text("Title",30,3,80,PdfStyle.style().bold(true));
                }).padding(1),
                when(false,() -> {throw new AssertionError();}),
                list(text("First"),list(text("Nested")).bullet(PdfList.Bullet.STAR).size(25))
                    .numbered(n -> n+")").gutter(32),
                table(columnsOf(fixed(100),null,auto())).row("A","B"))));
        check(result.pages==1 && result.bytes==Files.size(dest),"final statistics");
        try {
            expired[0].fill(new Rectangle2D.Double(),Color.RED);
            throw new AssertionError();
        } catch (IllegalStateException ex) { check(true,"canvas expired"); }
        Files.delete(dest);
        Files.delete(dir);
    }
}
