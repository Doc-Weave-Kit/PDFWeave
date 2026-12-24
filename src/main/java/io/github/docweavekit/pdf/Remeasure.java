package io.github.docweavekit.pdf;

import java.util.*;
import java.util.function.*;

/** Capture only provider results for one movable block or row group.
 * A second layout visits the same providers in order, at the new width.
 */
final class Remeasure {
    private final List<Object> values = new ArrayList<>();
    private int index;
    private boolean recording;

    @SuppressWarnings("unchecked")
    <T> T once(Supplier<T> provider) {
        if (recording) return provider.get();
        if (index == values.size()) {
            recording = true;
            try { values.add(provider.get()); }
            finally { recording = false; }
        }
        return (T)values.get(index++);
    }

    Box measure(PdfWeave pdf, Supplier<Box> layout) {
        Remeasure previous = pdf.active;
        pdf.active = this;
        index = 0;
        try { return layout.get(); }
        finally { pdf.active = previous; }
    }

    <T> Iterator<T> iterator(Iterable<T> source) {
        Iterator<T> input = once(source::iterator);
        return new Iterator<T>() {
            public boolean hasNext() { return once(input::hasNext); }
            public T next() { return once(input::next); }
        };
    }
}
