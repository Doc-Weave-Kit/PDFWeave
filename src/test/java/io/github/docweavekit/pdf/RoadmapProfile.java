package io.github.docweavekit.pdf;

import java.io.*;
import java.nio.file.*;
import java.lang.management.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static io.github.docweavekit.pdf.Blocks.*;

/** Separate JVM recommended for each combination. No timings are asserted by CI. */
public final class RoadmapProfile {
    public static void main(String[] args) throws Exception {
        String mode=args[0];
        int count=Integer.parseInt(args[1]);
        boolean unique=args.length>2 && args[2].equals("unique");
        Path path=Paths.get("target",mode+"-"+count+(unique ? "-unique" : "-repeat")+".pdf");
        MemoryMXBean heap=ManagementFactory.getMemoryMXBean();
        AtomicLong peak=new AtomicLong();
        ScheduledExecutorService samples=Executors.newSingleThreadScheduledExecutor();
        samples.scheduleAtFixedRate(()->peak.accumulateAndGet(heap.getHeapMemoryUsage().getUsed(),Math::max),
                0,2,TimeUnit.MILLISECONDS);
        int[] calls={0};
        long start=System.nanoTime();
        int pages;
        try (PdfWeave pdf=PdfWeave.open(path)) {
            if (mode.equals("table")) {
                pdf.theme(ReportTheme.report());
                pdf.page(Page.a4().add(table(1,1,1).header("Row","Region","Amount")
                    .rows(Collections.nCopies(count,0),n->cells(""+(++calls[0]),"West","125.03"))));
                if (calls[0]!=count) throw new AssertionError("Row count");
            } else if (mode.equals("code")) {
                StringBuilder source=new StringBuilder();
                for (int i=0;i<count;i++) source.append("int x = ").append(i).append("; // counter\n");
                pdf.page(Page.a4().add(card(code(source.toString()).lineNumbers().language(Language.JAVA))
                        .macos().title("Counter.java").allowSplit().repeatHeader()));
            } else {
                Shadow shadow=Shadow.of(s->s.mode(ShadowMode.valueOf(mode)));
                pdf.page(Page.fixed(200,720).margin(16).gap(12).add(each(Collections.nCopies(count,0),n->{
                    int index=calls[0]++;
                    return card(text("Quarterly revenue")).fixedWidth(132+(unique ? index*.025 : 0))
                            .padding(5).radius(6).shadow(shadow).style(PdfStyle.style().background("white"));
                })));
            }
            pages=pdf.pageCount();
        } finally { samples.shutdownNow(); }
        System.out.println(path+" "+(System.nanoTime()-start)/1000000+" "+peak.get()+" "+
                Files.size(path)+" "+pages+" "+calls[0]);
    }
}
