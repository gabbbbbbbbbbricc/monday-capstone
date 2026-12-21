package kg.ecla.monday.model;

/**
 * A section of Monday that the user names, such as "Study", "Home" or "Work". Every task list,
 * note, sketch and calendar belongs to one space, so different parts of life don't get mixed up.
 */
public class Space {

    private final String id;
    private String name;
    /** One of Sticker.THEMES; gives the space its colour in the tabs and the sidebar. */
    private String color;

    public Space(String id, String name, String color) {
        this.id = id;
        this.name = name;
        this.color = color;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    @Override
    public String toString() {
        return name; // shown in combo boxes
    }
}
