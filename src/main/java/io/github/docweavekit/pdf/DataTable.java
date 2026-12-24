package io.github.docweavekit.pdf;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Maps records lazily into the same row-group layout used by manual tables. */
public final class DataTable<T> {
    private final Column[] grid;
    private final String[] titles;
    private final List<DataColumn<T>> fields = new ArrayList<>();

    DataTable(List<DataColumn<T>> columns) {
        grid = grid(columns);
        titles = new String[columns.size()];
        for (int i = 0; i < titles.length; i++) {
            titles[i] = columns.get(i).title;
            fields.add(columns.get(i).snapshot());
        }
    }

    private static Column[] grid(List<? extends DataColumn<?>> columns) {
        Column[] grid = new Column[columns.size()];
        boolean equal = columns.stream().allMatch(c -> c.width == null);
        for (int i = 0; i < grid.length; i++) {
            Column width = columns.get(i).width;
            grid[i] = equal ? Blocks.percent(100.0 / grid.length) : width == null ? Blocks.auto() : width;
        }
        return grid;
    }

    public Table rows(Iterable<? extends T> data) {
        Table table = new Table(grid).header(titles);
        List<Function<T,Blocks.Cell>> mappers = new ArrayList<>();
        for (DataColumn<T> column : fields) mappers.add(column.mapper());
        return table.rows(data, record -> {
            Blocks.Cell[] row = new Blocks.Cell[fields.size()];
            for (int i = 0; i < row.length; i++) row[i] = mappers.get(i).apply(record);
            return row;
        });
    }
}
