package kg.ecla.monday.sync;

import kg.ecla.monday.model.AppData;
import kg.ecla.monday.model.CalendarLink;
import kg.ecla.monday.model.Sticker;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Reading a Moodle calendar and putting its deadlines into task lists. */
class CalendarSyncTest {

    private static final String ICS = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            UID:a1
            SUMMARY:Lab 3 is due
            CATEGORIES:JAVA101-25F Java Programming (Section 2)
            DTSTART:20990115T120000Z
            END:VEVENT
            BEGIN:VEVENT
            UID:a2
            SUMMARY:Lecture 5
            CATEGORIES:JAVA101-25F Java Programming (Section 2)
            DTSTART;VALUE=DATE:20990114
            END:VEVENT
            BEGIN:VEVENT
            UID:broken
            SUMMARY:No date
            END:VEVENT
            END:VCALENDAR
            """;

    @Test
    void readsEventsAndSkipsBrokenOnes() {
        List<CalendarSync.Event> events = CalendarSync.parse(ICS);
        assertEquals(2, events.size());
        assertEquals("Lab 3", events.get(0).title());
        assertTrue(events.get(0).deadline());
        assertFalse(events.get(1).deadline());
        assertEquals(LocalDateTime.of(2099, 1, 14, 23, 59), events.get(1).dueAt());
    }

    @Test
    void shortCourseNames() {
        assertEquals("Java Programming", CalendarSync.shortName("JAVA101-25F Java Programming (Section 2)"));
        assertEquals("Databases", CalendarSync.shortName("Databases"));
        assertEquals("CS-101", CalendarSync.shortName("CS-101"));
        assertTrue(CalendarSync.shortName("Introduction to Professional Communication and Academic Writing").endsWith("..."));
    }

    @Test
    void onlyHttpsLinksAreAccepted() {
        assertThrows(IllegalArgumentException.class, () -> CalendarSync.checkAddress("not a link"));
    }

    @Test
    void coursesBecomeListsAndVanishedTasksAreReported() {
        AppData data = AppData.createSampleData();
        CalendarLink college = data.addCalendar("College", "https://example.invalid/c.ics", data.spaceNamed("Study"));
        List<CalendarSync.Event> events = CalendarSync.parse(ICS);
        assertEquals(2, CalendarSync.apply(events, data, college).added());
        Sticker course = data.getStickers().stream().filter(s -> college.getId().equals(s.getCalendarId())).findFirst().orElseThrow();
        assertEquals("Java Programming", course.getSelectedList().getName());
        assertEquals("JAVA101-25F Java Programming (Section 2)", course.getSelectedList().getFullName());
        assertEquals(data.spaceNamed("Study").getId(), course.getSpaceId());
        assertEquals(0, CalendarSync.apply(events, data, college).added(), "nothing doubled");

        CalendarSync.Result result = CalendarSync.apply(events.subList(0, 1), data, college);
        assertEquals(List.of("Lecture 5"), result.gone().stream().map(g -> g.task().getText()).toList());
        assertTrue(CalendarSync.apply(List.of(), data, college).gone().isEmpty(), "an empty answer asks nothing");
    }
}
