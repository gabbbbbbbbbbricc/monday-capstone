package kg.ecla.monday.model;

/**
 * The four areas a task list belongs to, so that personal, household, college and Moodle tasks
 * are never mixed up. Lists made from the college calendar are always MOODLE.
 */
public enum ListArea {
    MY("My"),
    HOME("Home"),
    STUDY("Study"),
    MOODLE("Moodle");

    private final String label;

    ListArea(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Reads a saved name; anything unknown counts as one's own ("My"). */
    public static ListArea of(String name) {
        for (ListArea area : values()) {
            if (area.name().equals(name)) {
                return area;
            }
        }
        return MY;
    }
}
