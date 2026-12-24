package io.github.docweavekit.pdf;

import java.util.*;
import java.util.function.Consumer;
import static io.github.docweavekit.pdf.Language.*;

/** No recursion, regex backtracking or dependency on PDF types. */
final class SourceLexer implements Lexer {
    private final Language mode;
    private final Runnable check;
    private final Set<String> words=new HashSet<>();
    private final boolean markup,js,cLike;
    private String close;
    private Kind continued;
    private boolean tag,tagName;
    private int interpolation;

    SourceLexer(Language language,Runnable check,Collection<String> extra) {
        mode=Objects.requireNonNull(language);
        this.check=check;
        markup=mode==HTML || mode==XML;
        js=mode==JAVASCRIPT || mode==TYPESCRIPT;
        cLike=mode==JAVA || js || mode==CSS;
        if (js || mode==JAVA) add("if else for while do new class return this switch case default break continue import export from public static private protected extends implements interface throw throws try catch finally true false null void const abstract super instanceof typeof");
        if (js) add("let var function async await yield of in delete undefined get set");
        if (mode==TYPESCRIPT) add("type namespace declare string boolean number any never unknown readonly enum as");
        if (mode==JAVA) add("package final synchronized boolean byte int long short char float double enum native transient volatile strictfp assert record var");
        if (mode==SQL) add("select distinct top as from where join inner outer left right full on and or not is null create table view drop alter update set insert into values delete group by order asc desc having union all case when then else end with over partition count sum avg like in exists limit offset");
        if (mode==PYTHON) add("def class return yield from import as True False None if elif else try except finally for in while break continue and or not is lambda pass with raise global nonlocal assert async await");
        if (mode==SHELL) add("if then elif fi else for do done in case esac while until function export local return exit");
        if (mode==JSON || mode==YAML) add("true false null");
        if (mode==CSS) add("important inherit auto none flex grid block relative absolute");
        for (String value:extra) words.add(key(value));
    }
    private void add(String s) { Collections.addAll(words,s.split(" ")); }
    private String key(String s) { return mode==SQL ? s.toLowerCase(Locale.ROOT) : s; }
    private void tick(int i) { if ((i&1023)==0) check.run(); }
    private int quoted(String line,int i,String delimiter,Kind kind) {
        close=delimiter;
        continued=kind;
        while (i<line.length()) {
            tick(i);
            if (line.startsWith(delimiter,i)) {
                i+=delimiter.length();
                if (mode==SQL && kind==Kind.STRING && line.startsWith(delimiter,i)) {
                    i+=delimiter.length();
                    continue;
                }
                close=null;
                break;
            }
            if (js && delimiter.equals("`") && line.startsWith("${",i)) {
                interpolation=1;
                close=null;
                return i+2;
            }
            if (kind==Kind.STRING && line.charAt(i)=='\\' && i+1<line.length()) i++;
            i++;
        }
        if (close!=null && kind==Kind.STRING && delimiter.length()==1 && !delimiter.equals("`")
                && mode!=SQL && mode!=SHELL && !markup) close=null;
        return i;
    }
    private int number(String s,int i) {
        boolean hex=s.startsWith("0x",i) || s.startsWith("0X",i);
        if (hex) i+=2;
        boolean exponent=false,dot=false;
        while (i<s.length()) {
            tick(i);
            char ch=s.charAt(i);
            if (Character.digit(ch,hex ? 16 : 10)>=0 || ch=='_') i++;
            else if (ch=='.' && !dot && !exponent) { dot=true; i++; }
            else if (!hex && !exponent && (ch=='e' || ch=='E')) {
                exponent=true;
                i++;
                if (i<s.length() && "+-".indexOf(s.charAt(i))>=0) i++;
            } else break;
        }
        return i;
    }
    @Override public void scan(String s,Consumer<Token> emit) {
        int n=s.length();
        boolean initial=true;
        for (int i=0;i<n;) {
            check.run();
            int start=i;
            char ch=s.charAt(i);
            Kind kind;
            if (close!=null) {
                kind=continued;
                i=quoted(s,i,close,kind);
            } else if (mode==PLAIN && words.isEmpty()) {
                i=n;
                kind=Kind.PLAIN;
            } else if (Character.isWhitespace(ch)) {
                do { tick(i++); } while (i<n && Character.isWhitespace(s.charAt(i)));
                kind=Kind.PLAIN;
            } else if (markup && s.startsWith("<!--",i)) {
                kind=Kind.COMMENT;
                i=quoted(s,i+4,"-->",kind);
            } else if (markup && ch=='<') {
                tag=tagName=true;
                kind=Kind.PUNCTUATION;
                i++;
            } else if (markup && ch=='>') {
                tag=false;
                kind=Kind.PUNCTUATION;
                i++;
            } else if (markup && !tag) {
                while (i<n && s.charAt(i)!='<') tick(i++);
                kind=Kind.PLAIN;
            } else if ((mode==JAVA || js) && s.startsWith("//",i) || mode==SQL && s.startsWith("--",i)
                    || ch=='#' && (mode==PYTHON || mode==SHELL || mode==YAML || mode==INI || mode==PROPERTIES)
                    || mode==INI && ch==';' || mode==PROPERTIES && initial && ch=='!') {
                i=n;
                kind=Kind.COMMENT;
            } else if ((cLike || mode==SQL) && s.startsWith("/*",i)) {
                kind=Kind.COMMENT;
                i=quoted(s,i+2,"*/",kind);
            } else if (mode==INI && initial && ch=='[') {
                i=n;
                kind=Kind.TAG;
            } else if (ch=='"' || ch=='\'' || (js || mode==SQL) && ch==96 || mode==SQL && ch=='[') {
                String d=ch=='[' ? "]" : Character.toString(ch);
                if ((mode==PYTHON || mode==JAVA && ch=='"') && s.startsWith(d+d+d,i)) d=d+d+d;
                kind=Kind.STRING;
                i=quoted(s,i+d.length(),d,kind);
            } else if (Character.isDigit(ch)) {
                kind=Kind.NUMBER;
                i=number(s,i);
            } else if (Character.isJavaIdentifierStart(s.codePointAt(i)) || mode==CSS && ch=='-') {
                i+=Character.charCount(s.codePointAt(i));
                while (i<n) {
                    tick(i);
                    int cp=s.codePointAt(i);
                    if (!Character.isJavaIdentifierPart(cp) && !((markup || mode==CSS) && cp=='-')) break;
                    i+=Character.charCount(cp);
                }
                if (markup) { kind=tagName ? Kind.TAG : Kind.ATTRIBUTE; tagName=false; }
                else if ((mode==INI || mode==PROPERTIES || mode==YAML) && initial) kind=Kind.ATTRIBUTE;
                else kind=words.contains(key(s.substring(start,i))) ? Kind.KEYWORD : Kind.IDENTIFIER;
            } else {
                i+=Character.charCount(s.codePointAt(i));
                if (interpolation>0 && ch=='{') interpolation++;
                if (interpolation>0 && ch=='}' && --interpolation==0) {
                    close="`";
                    continued=Kind.STRING;
                }
                kind="{}[](),.;:".indexOf(ch)>=0 ? Kind.PUNCTUATION : Kind.OPERATOR;
            }
            if (kind!=Kind.PLAIN) initial=false;
            emit.accept(new Token(start,i,kind));
        }
    }
}
