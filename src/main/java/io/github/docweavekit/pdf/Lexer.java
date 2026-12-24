package io.github.docweavekit.pdf;

import java.util.*;
import java.util.function.Consumer;

/** Stateful line scanner. Offsets are half-open UTF-16 ranges within one logical line. */
@FunctionalInterface
public interface Lexer {
    enum Kind { PLAIN, KEYWORD, IDENTIFIER, NUMBER, OPERATOR, COMMENT, STRING, PUNCTUATION, TAG, ATTRIBUTE }
    final class Token {
        public final int start,end;
        public final Kind kind;
        public Token(int start,int end,Kind kind) {
            if (start<0 || end<=start) throw new IllegalArgumentException("Empty or reversed token");
            this.start=start;
            this.end=end;
            this.kind=Objects.requireNonNull(kind);
        }
        public String text(String source) { return source.substring(start,end); }
    }
    void scan(String line,Consumer<Token> emit);
    static Lexer of(Language language,String... keywords) {
        return new SourceLexer(language,()->{},Arrays.asList(keywords));
    }
    default List<Token> tokens(String line) {
        List<Token> result=new ArrayList<>();
        scan(line,token->{
            int last=result.isEmpty() ? 0 : result.get(result.size()-1).end;
            if (token.start<last || token.end>line.length() || splitsPair(line,token.start) || splitsPair(line,token.end))
                throw new IllegalArgumentException("Invalid lexer range at "+token.start);
            if (last<token.start) result.add(new Token(last,token.start,Kind.PLAIN));
            result.add(token);
        });
        int last=result.isEmpty() ? 0 : result.get(result.size()-1).end;
        if (last<line.length()) result.add(new Token(last,line.length(),Kind.PLAIN));
        return result;
    }
    static boolean splitsPair(String s,int i) {
        return i>0 && i<s.length() && Character.isHighSurrogate(s.charAt(i-1)) && Character.isLowSurrogate(s.charAt(i));
    }
}
