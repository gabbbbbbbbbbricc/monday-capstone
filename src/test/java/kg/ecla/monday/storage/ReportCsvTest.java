package kg.ecla.monday.storage;

import kg.ecla.monday.model.ListReport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The report by list as a CSV file. */
class ReportCsvTest {

    @TempDir Path folder;

    @Test
    void oneLinePerListWithTotals() {
        String csv = ReportCsv.text(List.of(new ListReport("Java", 4, 1, 2)));
        assertEquals("List,Tasks,Open,Overdue,Done,Finished %\r\nJava,4,3,2,1,25\r\n", csv);
    }

    @Test
    void namesWithCommasQuotesAndFormulasAreSafe() {
        assertEquals("\"Home, garden\"", ReportCsv.cell("Home, garden"));
        assertEquals("\"Say \"\"hi\"\"\"", ReportCsv.cell("Say \"hi\""));
        assertEquals("'=1+1", ReportCsv.cell("=1+1"));
        assertEquals("Учёба", ReportCsv.cell("Учёба"));
    }

    @Test
    void fileIsUtf8ForExcel() throws Exception {
        Path file = folder.resolve("report.csv");
        ReportCsv.save(List.of(new ListReport("Учёба", 1, 0, 0)), file);
        byte[] bytes = Files.readAllBytes(file);
        assertEquals((byte) 0xEF, bytes[0]);
        assertTrue(new String(bytes, StandardCharsets.UTF_8).contains("Учёба,1,1,0,0,0"));
    }
}
