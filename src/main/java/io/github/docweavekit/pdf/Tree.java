package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

import io.github.docweavekit.pdf.Styles.Style;

import java.util.*;
import java.util.function.Consumer;

/** One measured, indivisible tree. Components can be nested in any node. */
public final class Tree extends Block<Tree> {
    public enum Direction {
        TOP_DOWN,
        BOTTOM_UP,
        LEFT_RIGHT,
        RIGHT_LEFT
    }

    public enum Align {
        LEFT,
        CENTER,
        RIGHT
    }

    public enum LevelAlign {
        START,
        MIDDLE,
        END
    }

    final Node root;
    final Connector connector = new Connector();
    Direction direction;
    Align align, nodeAlign;
    LevelAlign levelAlign;
    Double levelGap, siblingGap, nodeWidth, minNodeHeight;
    boolean equalWidth, equalHeight, fit;
    Boolean wrap;

    Tree(Node root) {
        super("tree");
        this.root = Objects.requireNonNull(root);
    }

    public Tree direction(Direction value) {
        direction = Objects.requireNonNull(value);
        return this;
    }

    public Tree align(Align value) {
        align = Objects.requireNonNull(value);
        return this;
    }

    public Tree nodeAlign(Align value) {
        nodeAlign = Objects.requireNonNull(value);
        return this;
    }

    public Tree levelAlign(LevelAlign value) {
        levelAlign = Objects.requireNonNull(value);
        return this;
    }

    public Tree levelGap(double v) {
        levelGap = nonnegative(v);
        return this;
    }

    public Tree siblingGap(double v) {
        siblingGap = nonnegative(v);
        return this;
    }

    public Tree nodeWidth(String value) { return nodeWidth(Blocks.points(value)); }

    public Tree nodeWidth(double v) {
        nodeWidth = positive(v);
        return this;
    }

    public Tree minNodeHeight(double v) {
        minNodeHeight = nonnegative(v);
        return this;
    }

    public Tree equalNodeWidth() {
        equalWidth = true;
        return this;
    }

    public Tree equalNodeHeight() {
        equalHeight = true;
        return this;
    }

    public Tree wrap(boolean enabled) {
        wrap = enabled;
        return this;
    }

    public Tree noWrap() {
        return wrap(false);
    }

    public Tree fitWidth() {
        fit = true;
        return this;
    }

    public Tree connector(Consumer<Connector> style) {
        style.accept(connector);
        return this;
    }

    @Override
    Box content(PdfWeave pdf, Style style, double width) {
        return new TreeLayout(this, pdf, style, width).box();
    }

    static String key(String v) {
        return v.toUpperCase(Locale.ROOT).replace('-', '_');
    }

    static void validateOption(String k, String v) {
        switch (k) {
            case "tree-direction":
                Direction.valueOf(key(v));
                break;
            case "tree-align":
            case "node-align":
                Align.valueOf(key(v));
                break;
            case "level-align":
                LevelAlign.valueOf(key(v));
                break;
            case "node-width":
                positive(Styles.length(v));
                break;
            default:
                Styles.length(v);
        }
    }

    public static final class Node extends Padded<Node> {
        final Component component;
        final List<Node> children = new ArrayList<>();
        final Connector incoming = new Connector(), outgoing = new Connector();
        String classes = "";
        Double width, minWidth, maxWidth, minHeight;
        Boolean wrap;

        Node(Component value, Node... children) {
            component = Objects.requireNonNull(value);
            add(children);
        }

        public Node add(Node... nodes) {
            for (Node n : nodes) children.add(Objects.requireNonNull(n));
            return this;
        }

        public Node role(String classes) {
            this.classes = classes;
            return this;
        }

        public Node width(String value) { return width(Blocks.points(value)); }

        public Node width(double v) {
            width = positive(v);
            return this;
        }

        public Node autoWidth() {
            width = 0d;
            return this;
        }

        public Node minWidth(String value) { return minWidth(Blocks.points(value)); }

        public Node minWidth(double v) {
            minWidth = nonnegative(v);
            return this;
        }

        public Node maxWidth(String value) { return maxWidth(Blocks.points(value)); }

        public Node maxWidth(double v) {
            maxWidth = positive(v);
            return this;
        }

        public Node minHeight(double v) {
            minHeight = nonnegative(v);
            return this;
        }

        public Node wrap(boolean enabled) {
            wrap = enabled;
            return this;
        }

        public Node noWrap() {
            return wrap(false);
        }

        public Node incoming(Consumer<Connector> style) {
            style.accept(incoming);
            return this;
        }

        public Node outgoing(Consumer<Connector> style) {
            style.accept(outgoing);
            return this;
        }
    }
}
