package kg.ecla.monday.storage;

import kg.ecla.monday.model.ListReport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The report by list as a CSV file, which Excel and Google Sheets open as a table. List names are
 * written as they are; quotes, commas and line breaks in them are escaped the CSV way.
 */
public final class ReportCsv {

    /** Makes Excel read the file as UTF-8, so Russian letters stay readable. */
    private static final String BOM = "\uFEFF";

    private ReportCsv() {
    }

    public static String text(List<ListReport> rows) {
        StringBuilder csv = new StringBuilder("List,Tasks,Open,Overdue,Done,Finished %\r\n");
        for (ListReport row : rows) {
            csv.append(cell(row.listName())).append(',').append(row.total()).append(',').append(row.open())
                    .append(',').append(row.overdue()).append(',').append(row.done()).append(',')
                    .append(row.percentDone()).append("\r\n");
        }
        return csv.toString();
    }

    public static void save(List<ListReport> rows, Path file) throws IOException {
        Files.writeString(file, BOM + text(rows), StandardCharsets.UTF_8);
    }

    /** A cell with a comma, a quote or a line break goes in quotes, and its quotes are doubled. */
    static String cell(String value) {
        // A leading =, +, - or @ would make Excel run the cell as a formula.
        String safe = value.matches("^[=+\\-@].*") ? "'" + value : value;
        return safe.matches("(?s).*[\",\\r\\n].*") ? '"' + safe.replace("\"", "\"\"") + '"' : safe;
    }
}
