import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GradeManagerSystemTest {

    @Test
    void autoSeedsAndPersistsAcrossRestarts(@TempDir Path tempDir) {
        Path dbPath = tempDir.resolve("test.db");
        Path starterCsv = Paths.get("sample_student_grades.csv");

        GradeManager first = new GradeManager(
                dbPath, starterCsv, new Scanner(""), new PrintStream(new ByteArrayOutputStream()));
        assertNotNull(first.login("admin", "admin123"));
        assertEquals(5, first.getStudents().size());

        // Add student, record marks, and change course credit weight (auto-saved to SQLite)
        first.addStudent(new Student(106, "Meera Nair"));
        first.recordMark(106, "math", 94.0);
        first.recordMark(106, "English", 82.0);
        first.setCourseCredits("English", 5.0);

        // Open a completely fresh GradeManager instance pointing to the same SQLite DB
        GradeManager second = new GradeManager(
                dbPath, starterCsv, new Scanner(""), new PrintStream(new ByteArrayOutputStream()));
        assertNotNull(second.login("teacher", "teacher123"));
        assertEquals(6, second.getStudents().size());

        Student meera = second.findStudentById(106);
        assertNotNull(meera);
        assertEquals("Meera Nair", meera.getName());
        assertEquals(94.0, meera.getGrade("Math"), 1e-9);
        assertEquals(82.0, meera.getGrade("English"), 1e-9);
        assertEquals(5.0, second.getCourseCredits().get("English"), 1e-9);

        // Weighted GPA with Math=4.0 (A=4.0) and English=5.0 (B-=2.7)
        double expectedWeightedGpa = (4.0 * 4.0 + 2.7 * 5.0) / 9.0;
        assertEquals(expectedWeightedGpa, meera.getWeightedGpa(second.getCourseCredits()), 1e-9);
    }

    @Test
    void roleBasedAccessControlAndDuplicatePrevention(@TempDir Path tempDir) {
        Path dbPath = tempDir.resolve("rbac.db");
        GradeManager manager = new GradeManager(
                dbPath, Paths.get("sample_student_grades.csv"),
                new Scanner(""), new PrintStream(new ByteArrayOutputStream()));

        // Unauthenticated requests must fail
        assertThrows(SecurityException.class, manager::getStudents);
        assertThrows(SecurityException.class, () -> manager.recordMark(101, "Math", 90));

        // Invalid login fails
        assertNull(manager.login("admin", "wrongpass"));

        // Teacher can record marks and view analytics, but cannot add/delete students, change credits, or manage users
        User teacher = manager.login("teacher", "teacher123");
        assertNotNull(teacher);
        assertEquals(User.Role.TEACHER, teacher.getRole());

        manager.recordMark(101, "Math", 99.0);
        assertEquals(99.0, manager.findStudentById(101).getGrade("Math"), 1e-9);
        assertNotNull(manager.getCohortAnalytics());

        assertThrows(SecurityException.class, () -> manager.addStudent(new Student(200, "Blocked")));
        assertThrows(SecurityException.class, () -> manager.deleteStudent(101));
        assertThrows(SecurityException.class, () -> manager.setCourseCredits("Math", 5.0));
        assertThrows(SecurityException.class, () -> manager.createUser("u2", "User Two", "pass123", User.Role.TEACHER));
        assertThrows(SecurityException.class, manager::getUsers);

        // Admin can perform privileged actions and create new teacher accounts
        manager.logout();
        User admin = manager.login("admin", "admin123");
        assertNotNull(admin);
        assertThrows(IllegalArgumentException.class, () -> manager.addStudent(new Student(101, "Duplicate")));

        manager.createUser("prof_rao", "Prof. Rao", "secret123", User.Role.TEACHER);
        assertEquals(3, manager.getUsers().size());
        manager.logout();
        assertNotNull(manager.login("prof_rao", "secret123"));
    }

    @Test
    void analyticsComputesAccurateMeanMedianStdDevAndRankings(@TempDir Path tempDir) {
        assertEquals(88.0, AnalyticsService.computeMedian(List.of(95.0, 65.0, 88.0)), 1e-9);
        assertEquals(90.0, AnalyticsService.computeMedian(List.of(95.0, 88.0, 92.0, 79.0)), 1e-9);
        assertEquals(2.0, AnalyticsService.computeStdDev(List.of(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0)), 1e-9);

        Path dbPath = tempDir.resolve("analytics.db");
        GradeManager manager = new GradeManager(
                dbPath, Paths.get("sample_student_grades.csv"),
                new Scanner(""), new PrintStream(new ByteArrayOutputStream()));
        manager.login("admin", "admin123");
        manager.addStudent(new Student(199, "Ungraded Student"));

        AnalyticsService.CohortAnalytics analytics = manager.getCohortAnalytics();
        assertEquals(6, analytics.totalStudents);
        assertEquals(5, analytics.gradedStudents);
        assertEquals(100.0, analytics.passRatePercent, 1e-9);
        assertEquals(83.45, analytics.meanScore, 1e-9);
        assertEquals(88.50, analytics.medianScore, 1e-9);
        assertEquals("Diya Patel", analytics.rankings.get(0).student.getName());
        assertEquals(1, analytics.rankings.get(0).rank);
        assertEquals("Vikram Singh", analytics.rankings.get(4).student.getName());
        assertEquals(5, analytics.rankings.get(4).rank);
    }

    @Test
    void cliWorkflowLogsInSavesMarksExportsCsvAndExits(@TempDir Path tempDir) throws IOException {
        Path dbPath = tempDir.resolve("cli.db");
        Path exportCsv = tempDir.resolve("cli_export.csv");
        String scriptedInput = String.join("\n",
                "admin",
                "admin123",
                "1",
                "106",
                "Kabir Verma",
                "y",
                "Math",
                "96",
                "n",
                "3",
                "4",
                "7",
                exportCsv.toString(),
                "0"
        ) + "\n";

        ByteArrayOutputStream outputBuffer = new ByteArrayOutputStream();
        GradeManager cli = new GradeManager(
                dbPath,
                Paths.get("sample_student_grades.csv"),
                new Scanner(scriptedInput),
                new PrintStream(outputBuffer, true, StandardCharsets.UTF_8));
        cli.runCliSession();

        String output = outputBuffer.toString(StandardCharsets.UTF_8);
        assertTrue(output.contains("Signed in as System Administrator [ADMIN]"));
        assertTrue(output.contains("Kabir Verma"));
        assertTrue(output.contains("CLASS AVERAGE, MEDIAN & ANALYTICS SUMMARY"));
        assertTrue(output.contains("TABULAR ACADEMIC GRADE SHEET"));
        assertTrue(Files.exists(exportCsv));
    }
}
