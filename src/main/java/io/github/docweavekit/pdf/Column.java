package io.github.docweavekit.pdf;

import static io.github.docweavekit.pdf.Blocks.*;

/** A fixed point width, a percentage of the grid or its sole flexible column. */
public final class Column {
    enum Unit {
        POINTS,
        PERCENT,
        AUTO
    }

    final Unit unit;
    final double value;

    Column(Unit unit, double value) {
        this.unit = unit;
        this.value = unit == Unit.AUTO ? 0 : positive(value);
        if (unit == Unit.PERCENT && value > 100)
            throw new IllegalArgumentException("Percentage exceeds 100");
    }

    static final class Grid {
        final Column[] columns;
        final double points, fraction;
        final boolean remainder;

        Grid(Column[] cols) {
            if (cols.length == 0) throw new IllegalArgumentException("Empty table grid");
            columns = cols.clone();
            double fixed = 0, percent = 0;
            int autos = 0;
            for (Column c : columns)
                switch (c.unit) {
                    case POINTS:
                        fixed += c.value;
                        break;
                    case PERCENT:
                        percent += c.value;
                        break;
                    case AUTO:
                        autos++;
                        break;
                }
            if (autos > 1) throw new IllegalArgumentException("Only one auto column is allowed");
            if (percent > 100 + 1e-9 || percent >= 100 - 1e-9 && (autos > 0 || fixed > 0))
                throw new IllegalArgumentException("No room for remaining columns");
            if (autos == 0 && fixed == 0 && Math.abs(percent - 100) > 1e-9)
                throw new IllegalArgumentException(
                        "Percent columns must total 100 or include auto()");
            points = fixed;
            fraction = percent / 100;
            remainder = autos == 1;
        }

        double natural() {
            return remainder || points == 0 ? 0 : points / (1 - fraction);
        }

        double[] offsets(double available) {
            double remaining = available * (1 - fraction) - points;
            if (remainder ? remaining <= 1e-7 : Math.abs(remaining) > .001)
                throw new IllegalArgumentException(
                        "Column widths do not fit table inner width " + available);
            double[] x = new double[columns.length + 1];
            for (int i = 0; i < columns.length; i++) {
                Column c = columns[i];
                double width =
                        c.unit == Unit.AUTO
                                ? remaining
                                : c.unit == Unit.PERCENT ? available * c.value / 100 : c.value;
                x[i + 1] = x[i] + width;
            }
            x[columns.length] = available;
            return x;
        }
    }
}
