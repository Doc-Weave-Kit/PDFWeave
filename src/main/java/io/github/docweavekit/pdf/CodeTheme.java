package io.github.docweavekit.pdf;

import java.util.*;
import static io.github.docweavekit.pdf.Lexer.Kind.*;

/** Immutable syntax palette. */
public final class CodeTheme {
    public static final CodeTheme GITHUB_LIGHT=new CodeTheme("#ffffff","#24292f","#f6f8fa","#65717e",
            "#cf222e","#0a3069","#6e7781","#0550ae","#8250df");
    public static final CodeTheme GITHUB_DARK=new CodeTheme("#0d1117","#e6edf3","#161b22","#8b949e",
            "#ff7b72","#a5d6ff","#8b949e","#79c0ff","#d2a8ff");
    public static final CodeTheme DRACULA=new CodeTheme("#282a36","#f8f8f2","#22242e","#969db5",
            "#ff79c6","#f1fa8c","#93a1cc","#bd93f9","#50fa7b");

    final String background,gutter,numbers,foreground;
    private final EnumMap<Lexer.Kind,PdfStyle> tokens;
    private CodeTheme(String bg,String fg,String g,String n,String kw,String str,String note,String num,String tag) {
        background=bg; foreground=fg; gutter=g; numbers=n;
        tokens=new EnumMap<>(Lexer.Kind.class);
        tokens.put(KEYWORD,PdfStyle.style().color(kw));
        tokens.put(STRING,PdfStyle.style().color(str));
        tokens.put(COMMENT,PdfStyle.style().color(note).italic());
        tokens.put(NUMBER,PdfStyle.style().color(num));
        tokens.put(TAG,PdfStyle.style().color(tag));
        tokens.put(ATTRIBUTE,PdfStyle.style().color(num));
        tokens.put(OPERATOR,PdfStyle.style().color(kw));
    }
    private CodeTheme(CodeTheme src,String bg,String fg,String g,String n) {
        background=bg; foreground=fg; gutter=g; numbers=n;
        tokens=new EnumMap<>(src.tokens);
    }
    PdfStyle get(Lexer.Kind kind) { return tokens.get(kind); }
    public CodeTheme colors(String bg,String fg,String gutter,String numbers) {
        return new CodeTheme(this,bg,fg,gutter,numbers);
    }
    public CodeTheme token(Lexer.Kind kind,PdfStyle style) {
        CodeTheme copy=new CodeTheme(this,background,foreground,gutter,numbers);
        copy.tokens.put(kind,Objects.requireNonNull(style));
        return copy;
    }
}
