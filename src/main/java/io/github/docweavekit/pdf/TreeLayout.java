package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Tree.*;

import io.github.docweavekit.pdf.Styles.Style;

import java.awt.geom.AffineTransform;
import java.util.*;

/** Measure a node's width before its height. This keeps lazy child components single-pass. */
final class TreeLayout {
    private final Tree tree;
    private final PdfWeave pdf;
    private final Style parent;
    private final double available;
    private final Direction direction;
    private final Align align, nodeAlign;
    private final LevelAlign levelAlign;
    private final boolean horizontal;
    private final double siblingGap, levelGap, defaultWidth, minHeight;
    private final List<Level> levels = new ArrayList<>();
    private final List<Item> items = new ArrayList<>();
    private final Set<Node> active =
            Collections.newSetFromMap(new IdentityHashMap<Node, Boolean>());
    private final Item root;
    private double breadth, depth;

    private static final class Level {
        double size, position, before, after, join;
        final List<Item> nodes = new ArrayList<>();
    }

    static final class Item {
        final Style style;
        final Block<?> block;
        final List<Item> children = new ArrayList<>();
        final Connector line;
        final Connector stem;
        final Level level;
        double min, max, preferred, width, height, space, center, front, back, sideRoom;
        Box box;

        Item(Style style, Block<?> block, Connector line, Connector stem, Level level) {
            this.style = style;
            this.block = block;
            this.line = line;
            this.stem = stem;
            this.level = level;
        }
    }

    TreeLayout(Tree tree, PdfWeave pdf, Style parent, double width) {
        this.tree = tree;
        this.pdf = pdf;
        this.parent = parent;
        available = width;
        direction =
                tree.direction != null
                        ? tree.direction
                        : Direction.valueOf(key(parent.optionOr("tree-direction", "top-down")));
        horizontal = direction == Direction.LEFT_RIGHT || direction == Direction.RIGHT_LEFT;
        align =
                tree.align != null
                        ? tree.align
                        : Align.valueOf(key(parent.optionOr("tree-align", "center")));
        nodeAlign =
                tree.nodeAlign != null
                        ? tree.nodeAlign
                        : Align.valueOf(key(parent.optionOr("node-align", "center")));
        levelAlign =
                tree.levelAlign != null
                        ? tree.levelAlign
                        : LevelAlign.valueOf(key(parent.optionOr("level-align", "middle")));
        siblingGap = option(tree.siblingGap, "sibling-gap", 16);
        levelGap = option(tree.levelGap, "level-gap", 30);
        defaultWidth = option(tree.nodeWidth, "node-width", 0);
        minHeight = option(tree.minNodeHeight, "min-node-height", 0);
        Style connector = pdf.styles.resolve(parent, "connector", "");
        Connector base = Connector.defaults();
        if (connector.options != null) connector.options.forEach(base::property);
        base.overlay(tree.connector);
        root = build(tree.root, base, base, 0);
        if (tree.equalWidth) equalizeWidths();
    }

    // Use the intersection of every node's constraints, including exact widths.
    private void equalizeWidths() {
        double lower = 0, upper = Double.POSITIVE_INFINITY, preferred = 0;
        for (Item item : items) {
            lower = Math.max(lower, item.min);
            upper = Math.min(upper, item.max);
            preferred = Math.max(preferred, item.preferred);
        }
        if (lower > upper + .001)
            throw new IllegalArgumentException("No common node width satisfies all constraints");
        for (Item item : items) {
            item.min = lower;
            item.preferred = Math.min(preferred, upper);
        }
    }

    private double option(Double value, String key, double fallback) {
        return value != null
                ? value
                : Styles.length(parent.optionOr(key, Double.toString(fallback)));
    }

    // Freeze group lambdas once. A node's intrinsic pass must not call a data provider twice.
    private Block<?> prepare(Component component) {
        Block<?> block = component.render();
        if (!(block instanceof Group)) return block;
        Group g = (Group) block;
        Component[] children = new Component[g.children.length];
        for (int i = 0; i < children.length; i++) children[i] = prepare(g.children[i]);
        Group result = new Group(g.element,g.weights, g.gap, children).role(g.classes);
        g.copyPadding(result);
        result.inline = g.inline;
        result.id = g.id;
        result.alignment = g.alignment;
        result.justify = g.justify;
        result.basis = g.basis;
        result.flex = g.flex;
        return result;
    }

    // [minimum, preferred] including insets, at the current font size.
    private double[] intrinsic(Block<?> block, Style parent) {
        Style s = block.style(pdf, parent);
        double[] range;
        if (block instanceof Text) range = ((Text) block).intrinsic(pdf, s);
        else if (block instanceof Picture) {
            Picture p = (Picture) block;
            double w = p.width > 0 ? p.width : p.svg != null ? p.svg.width : p.image.getWidth();
            range = new double[] {1, w};
        } else if (block instanceof Group) {
            Group g = (Group) block;
            range = new double[2];
            double sum = 0;
            if (g.weights != null) for (double d : g.weights) sum += positive(d);
            for (int i = 0; i < g.children.length; i++) {
                double[] child = intrinsic((Block<?>) g.children[i], s);
                for (int k = 0; k < 2; k++)
                    range[k] =
                            Math.max(
                                    range[k],
                                    child[k] * (g.weights == null ? 1 : sum / g.weights[i]));
            }
            if (g.weights != null)
                for (int k = 0; k < 2; k++) range[k] += g.gap * (g.weights.length - 1);
        } else if (block instanceof Table) {
            Table table = (Table) block;
            double w = table.preferred(s, available);
            return new double[] {table.requiredWidth(s), w};
        } else range = new double[] {1, block instanceof Space ? 1 : available};
        for (int k = 0; k < 2; k++) range[k] += s.pad[1] + s.pad[3];
        return range;
    }

    private Item build(Node node, Connector base, Connector inherited, int index) {
        if (index > 256 || !active.add(node))
            throw new IllegalArgumentException("Cyclic tree or depth over 256");
        if (index == levels.size()) levels.add(new Level());
        Level level = levels.get(index);
        Style s = pdf.styles.resolve(parent, "node", node.classes);
        node.applyPadding(s);
        if (tree.wrap != null) s.wrap = tree.wrap;
        if (node.wrap != null) s.wrap = node.wrap;
        s.min = Math.max(minHeight, node.minHeight == null ? s.min : node.minHeight);
        Connector edge = new Connector().overlay(inherited).overlay(node.incoming);
        Connector stem = new Connector().overlay(base).overlay(node.outgoing);
        Item item = new Item(s, prepare(node.component), edge, stem, level);
        items.add(item);
        level.nodes.add(item);
        double fixed = node.width == null ? defaultWidth : node.width;
        double min = node.minWidth == null ? s.minWidth : node.minWidth;
        double max =
                node.maxWidth == null
                        ? (s.maxWidth == 0 ? Double.POSITIVE_INFINITY : s.maxWidth)
                        : node.maxWidth;
        if (min > max) throw new IllegalArgumentException("Node minWidth exceeds maxWidth");
        item.max = fixed > 0 ? fixed : max;
        if (fixed > 0) {
            if (fixed < min || fixed > max)
                throw new IllegalArgumentException("Fixed node outside width limits");
            item.min = item.preferred = fixed;
        } else {
            double[] size = intrinsic(item.block, s);
            double pads = s.pad[1] + s.pad[3];
            item.min = Math.max(min, pads + Math.max(1, size[0]));
            if (item.min > max + .001)
                throw new IllegalArgumentException("Node content cannot fit maxWidth");
            item.preferred = Math.min(max, Math.max(item.min, pads + size[1]));
        }
        if (index > 0 && edge.route != Connector.Route.NONE) {
            Level previous = levels.get(index - 1);
            previous.after =
                    Math.max(previous.after, edge.start.reserve(edge.width) + edge.width + 1);
            level.before = Math.max(level.before, edge.end.reserve(edge.width) + edge.width + 1);
            item.sideRoom = edge.end.breadth(edge.width) + edge.width;
        }
        if (!node.children.isEmpty() && stem.route != Connector.Route.NONE) {
            item.sideRoom = Math.max(item.sideRoom, stem.start.breadth(stem.width) + stem.width);
            level.after = Math.max(level.after, stem.start.reserve(stem.width) + stem.width + 1);
        }
        for (Node child : node.children) item.children.add(build(child, base, stem, index + 1));
        active.remove(node);
        return item;
    }

    private double axis(Item item) {
        return horizontal ? item.width : item.height;
    }

    private double cross(Item item) {
        return horizontal ? item.height : item.width;
    }

    private double space(Item item) {
        double children = Math.max(0, item.children.size() - 1) * siblingGap;
        for (Item child : item.children) children += space(child);
        return item.space = Math.max(Math.max(cross(item), item.sideRoom), children);
    }

    private double gap(int i) {
        return Math.max(levelGap, levels.get(i).after + levels.get(i + 1).before);
    }

    private double widths(double fraction) {

        for (Item item : items) item.width = item.min + (item.preferred - item.min) * fraction;

        if (!horizontal) return space(root);
        double result = 0;
        for (int i = 0; i < levels.size(); i++) {
            double level = 0;
            for (Item it : levels.get(i).nodes) level = Math.max(level, it.width);
            result += level + (i == 0 ? 0 : gap(i - 1));
        }
        return result;
    }

    private void measure() {
        if (widths(1) > available + .001) {
            if (widths(0) > available + .001) {
                if (!tree.fit)
                    throw new IllegalArgumentException(
                            "Tree exceeds available width. Reduce widths or call fitWidth()");
                widths(1);
            } else {
                double low = 0, high = 1;
                for (int k = 0; k < 40; k++) {
                    double middle = (low + high) / 2;
                    if (widths(middle) > available) high = middle;
                    else low = middle;
                }
                widths(low);
            }
        }
        double tallest = 0;
        for (Item item : items) {
            item.box = item.block.measure(pdf, item.style, item.style.inner(item.width));
            item.height = item.style.height(item.box.h);
            tallest = Math.max(tallest, item.height);
        }
        if (tree.equalHeight) for (Item item : items) item.height = tallest;
        breadth = space(root);
        for (int i = 0; i < levels.size(); i++) {
            Level level = levels.get(i);
            for (Item item : level.nodes) level.size = Math.max(level.size, axis(item));
            level.position = depth;
            depth += level.size;
            if (i + 1 < levels.size()) {
                double distance = gap(i);
                level.join =
                        depth
                                + level.after
                                + (distance - level.after - levels.get(i + 1).before) / 2;
                depth += distance;
            }
        }
        position(root, 0);
    }

    private void position(Item item, double start) {
        double free = item.space - cross(item);
        item.center =
                start
                        + cross(item) / 2
                        + (nodeAlign == Align.LEFT
                                ? 0
                                : nodeAlign == Align.RIGHT ? free : free / 2);
        double slack = item.level.size - axis(item);
        item.front =
                item.level.position
                        + (levelAlign == LevelAlign.START
                                ? 0
                                : levelAlign == LevelAlign.END ? slack : slack / 2);
        item.back = item.front + axis(item);
        double total = Math.max(0, item.children.size() - 1) * siblingGap;
        for (Item child : item.children) total += child.space;
        double offset = start + (item.space - total) / 2;
        for (Item child : item.children) {
            position(child, offset);
            offset += child.space + siblingGap;
        }
    }

    Box box() {
        measure();
        double w = horizontal ? depth : breadth, h = horizontal ? breadth : depth;
        double scale = tree.fit ? Math.min(1, available / w) : 1;
        double spare = available - w * scale;
        double dx = align == Align.LEFT ? 0 : align == Align.RIGHT ? spare : spare / 2;
        return new Box(
                h * scale, (canvas, x, y) -> canvas.scaled(x + dx, y, scale, () -> paint(canvas)));
    }

    private void paint(Canvas c) {
        // Connectors use a canonical downward axis. Text and pictures always stay upright.
        boolean reverse = direction == Direction.BOTTOM_UP || direction == Direction.RIGHT_LEFT;
        AffineTransform t =
                horizontal
                        ? new AffineTransform(0, 1, reverse ? -1 : 1, 0, reverse ? depth : 0, 0)
                        : new AffineTransform(1, 0, 0, reverse ? -1 : 1, 0, reverse ? depth : 0);
        for (Item item : items)
            if (!item.children.isEmpty()) TreeEdges.paint(c, t, item, item.level.join);
        for (Item item : items) {
            double a = reverse ? depth - item.back : item.front, b = item.center - cross(item) / 2;
            double x = horizontal ? a : b, y = horizontal ? b : a;
            Style s = item.style;
            c.panel(s, x, y, item.width, item.height);
            item.box.draw(c, x + s.pad[3], y + s.offset(item.height, item.box.h));
        }
    }
}
