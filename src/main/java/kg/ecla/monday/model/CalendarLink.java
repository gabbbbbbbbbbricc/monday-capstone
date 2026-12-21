package kg.ecla.monday.model;

/**
 * A calendar Monday reads deadlines from, such as the college Moodle, a course site or work.
 * The user names it; its courses become task lists in its space. The link is as secret as a
 * password (it opens the calendar without one), so it is stored encrypted.
 */
public class CalendarLink {

    private final String id;
    private String name;
    private String url;
    private String spaceId;

    public CalendarLink(String id, String name, String url, String spaceId) {
        this.id = id;
        this.name = name;
        this.url = url;
        this.spaceId = spaceId;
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

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getSpaceId() {
        return spaceId;
    }

    public void setSpaceId(String spaceId) {
        this.spaceId = spaceId;
    }
}
