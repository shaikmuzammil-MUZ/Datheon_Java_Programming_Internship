import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvServiceTest {

    @Test
    void rfc4180ParserHandlesQuotedCommasAndEscapedQuotes() {
        String[] fields = CsvService.parseCsvRow("104, \"Iyer, \"\"Ananya\"\"\", 91, 96");
        assertArrayEquals(new String[]{"104", "Iyer, \"Ananya\"", "91", "96"}, fields);

        assertThrows(IllegalArgumentException.class,
                () -> CsvService.parseCsvRow("104, \"Unclosed, 91"));
    }

    @Test
    void importParsesValidRowsCreditsAndSkipsMalformedDuplicates(@TempDir Path tempDir) throws IOException {
        Path csv = tempDir.resolve("input.csv");
        String content = "\uFEFF"
                + "student_id,name,math_score(4),english_score[3cr]\n"
                + "101,\"Sharma, Aarav\",88,79\n"
                + "101,Duplicate Id,90,90\n"
                + "0,Zero Id,80,80\n"
                + "102,Bad Score,105,80\n"
                + "103,Existing Id,70,75\n"
                + "104,Valid Student,92,\n";
        Files.writeString(csv, content, StandardCharsets.UTF_8);

        CsvService.CsvImportData result = CsvService.parseStudentCsv(csv, id -> id == 103);

        assertEquals(2, result.students.size());
        assertEquals("Sharma, Aarav", result.students.get(0).getName());
        assertEquals(88.0, result.students.get(0).getGrade("Math"), 1e-9);
        assertEquals(1, result.students.get(1).getGrades().size());
        assertEquals(4.0, result.courseCredits.get("Math"), 1e-9);
        assertEquals(3.0, result.courseCredits.get("English"), 1e-9);
        assertEquals(4, result.skippedCount);
        assertEquals(4, result.warnings.size());
    }

    @Test
    void exportReportCardsWritesValidQuotedCsv(@TempDir Path tempDir) throws IOException {
        Student s1 = new Student(101, "Iyer, Ananya");
        s1.setGrade("Math", 95.0);
        s1.setGrade("English", 90.0);

        Map<String, Double> credits = Map.of("Math", 4.0, "English", 3.0);
        List<String> courses = List.of("Math", "English");
        AnalyticsService.CohortAnalytics analytics =
                AnalyticsService.analyzeCohort(List.of(s1), courses, credits);

        Path exportPath = tempDir.resolve("report.csv");
        CsvService.exportReportCards(exportPath, List.of(s1), courses, credits, analytics);

        List<String> lines = Files.readAllLines(exportPath, StandardCharsets.UTF_8);
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).contains("Weighted GPA"));
        String[] exportedRow = CsvService.parseCsvRow(lines.get(1));
        assertEquals("1", exportedRow[0]);
        assertEquals("101", exportedRow[1]);
        assertEquals("Iyer, Ananya", exportedRow[2]);
        assertEquals("7.0", exportedRow[5]);
        assertEquals("92.50", exportedRow[6]);
        assertEquals("3.87", exportedRow[7]);
    }
}
