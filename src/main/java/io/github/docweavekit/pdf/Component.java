package io.github.docweavekit.pdf;

/** A reusable Java component. Render a fresh tree when the data is one-shot. */
@FunctionalInterface
public interface Component {
    Blocks.Block<?> render();
}
