package kg.ecla.monday.model;

/** One row of the report: how far one task list is. */
public record ListReport(String listName, int total, int done, int overdue) {

    public int open() {
        return total - done;
    }

    /** 0 to 100; an empty list counts as 0. */
    public int percentDone() {
        return total == 0 ? 0 : Math.round(100f * done / total);
    }
}
