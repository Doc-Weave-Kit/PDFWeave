package io.github.docweavekit.pdf;

import java.util.*;

/** Immutable defaults by component type or named role, optionally scoped to an enclosing role. */
public final class Theme {
    private final List<Entry> entries;
    private Theme(List<Entry> entries) { this.entries = entries; }
    public static Theme theme() { return new Theme(Collections.emptyList()); }

    public Theme role(String name, PdfStyle style) { return add(null,null,name,style); }
    public Theme element(String element, PdfStyle style) { return add(null,element,null,style); }
    public Theme within(String container, String element, String role, PdfStyle style) {
        return add(Objects.requireNonNull(container),element,role,style);
    }
    private Theme add(String scope,String element,String role,PdfStyle style) {
        if (role == null && element == null) throw new IllegalArgumentException("Missing element or role");
        List<Entry> copy = new ArrayList<>(entries);
        copy.add(new Entry(scope, element, role, Objects.requireNonNull(style)));
        return new Theme(copy);
    }
    void appendTo(List<Entry> target) { target.addAll(entries); }

    static final class Entry {
        final String scope, element, role;
        final PdfStyle style;
        Entry(String scope, String element, String role, PdfStyle style) {
            this.scope = scope;
            this.element = element;
            this.role = role;
            this.style = style;
        }
        void apply(Styles.Style target, String type, Styles.Style parent) {
            if (element != null && !element.equals(type)) return;
            if (role != null && !target.roles.contains(role)) return;
            if (scope != null && (parent == null || !parent.context.contains(scope))) return;
            target.matched = true;
            style.apply(target);
        }
    }
}
