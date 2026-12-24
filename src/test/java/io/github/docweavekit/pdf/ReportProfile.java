package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import java.io.*;
import java.lang.management.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Optional local measurements. Run this class in its own JVM. */
public final class ReportProfile {
    private static final OutputStream SINK = new OutputStream() {
        public void write(int i) {}
        public void write(byte[] b,int off,int n) {}
    };

    private static long render() throws Exception {
        long start=System.nanoTime();
        try (PdfWeave doc=PdfWeave.open(SINK)) {
            doc.theme(ReportTheme.report());
            for (int n=0;n<20;n++) doc.page(Page.a4().add(
                    text("Sales report").role("title").keepWithNext(),
                    rich().add("Sales increased across regions. ").bold("Europe").add(" led the quarter.").justify(),
                    table(2,1,1).header("Region","Count","Amount")
                        .rows(Collections.nCopies(150,"London"),v->cells(v,"42","12,450.00"))));
        }
        return (System.nanoTime()-start)/1000000;
    }

    private static long gc(boolean time) {
        long sum=0;
        for (GarbageCollectorMXBean b:ManagementFactory.getGarbageCollectorMXBeans())
            sum+=Math.max(0,time?b.getCollectionTime():b.getCollectionCount());
        return sum;
    }

    public static void main(String[] args) throws Exception {
        for(int i=0;i<4;i++) render();
        MemoryMXBean memory=ManagementFactory.getMemoryMXBean();
        AtomicLong peak=new AtomicLong();
        ScheduledExecutorService monitor=Executors.newSingleThreadScheduledExecutor();
        long count=gc(false),ms=gc(true);
        long[] times=new long[9];
        try {
            monitor.scheduleAtFixedRate(()->peak.accumulateAndGet(memory.getHeapMemoryUsage().getUsed(),
                    Math::max),0,2,TimeUnit.MILLISECONDS);
            for(int i=0;i<times.length;i++) times[i]=render();
        } finally { monitor.shutdownNow(); }
        Arrays.sort(times);
        System.out.println("median_ms="+times[4]+" sampled_peak_bytes="+peak.get()
                +" gc_count="+(gc(false)-count)+" gc_ms="+(gc(true)-ms));
        blocked();
    }

    private static void blocked() throws Exception {
        int jobs=4;
        ExecutorService pool=Executors.newFixedThreadPool(jobs);
        CountDownLatch ready=new CountDownLatch(jobs),release=new CountDownLatch(1);
        AtomicBoolean stop=new AtomicBoolean();
        List<Future<long[]>> results=new ArrayList<>();
        try {
            for(int j=0;j<jobs;j++) results.add(pool.submit(()->{
                long[] clock=new long[2];
                try (PdfWeave pdf=PdfWeave.open(SINK)) {
                    pdf.cancellationCheck(()->{
                        if(stop.get()) {
                            clock[1]=System.nanoTime();
                            throw new CancellationException();
                        }
                    });
                    pdf.page(Page.a4().add(table(1).rows(Collections.singletonList("one"),v->{
                        ready.countDown();
                        try { release.await(); }
                        catch(InterruptedException e) { throw new AssertionError(e); }
                        clock[0]=System.nanoTime();
                        return cells(v);
                    })));
                    throw new AssertionError("Cancellation missed");
                } catch(CancellationException expected) { return clock; }
            }));
            if(!ready.await(10,TimeUnit.SECONDS)) throw new AssertionError("Blocked provider timeout");
            long signal=System.nanoTime();
            stop.set(true);
            Thread.sleep(100);
            release.countDown();
            for(Future<long[]> f:results) {
                long[] clock=f.get(10,TimeUnit.SECONDS);
                System.out.println("blocked_us="+(clock[0]-signal)/1000+" checkpoint_us="+(clock[1]-clock[0])/1000);
            }
        } finally { release.countDown(); pool.shutdownNow(); }
    }
}
