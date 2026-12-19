import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StudentTest {

    @Test
    void constructorAndSettersValidateInputs() {
        assertThrows(IllegalArgumentException.class, () -> new Student(0, "Alice"));
        assertThrows(IllegalArgumentException.class, () -> new Student(-5, "Alice"));
        assertThrows(IllegalArgumentException.class, () -> new Student(101, null));
        assertThrows(IllegalArgumentException.class, () -> new Student(101, "   "));

        Student student = new Student(101, "  Aarav Sharma  ");
        assertEquals(101, student.getId());
        assertEquals("Aarav Sharma", student.getName());
        assertFalse(student.hasGrades());
        assertEquals(0.0, student.getAverageScore(), 1e-9);
        assertEquals(0.0, student.getCumulativeGpa(), 1e-9);
        assertEquals("N/A", student.getLetterGrade());

        assertThrows(IllegalArgumentException.class, () -> student.setId(0));
        assertThrows(IllegalArgumentException.class, () -> student.setName(" "));
    }

    @Test
    void scoreValidationAndCaseInsensitiveCoursesWork() {
        Student student = new Student(102, "Diya Patel");
        assertThrows(IllegalArgumentException.class, () -> student.setGrade(" ", 85));
        assertThrows(IllegalArgumentException.class, () -> student.setGrade("Math", -0.01));
        assertThrows(IllegalArgumentException.class, () -> student.setGrade("Math", 100.01));
        assertThrows(IllegalArgumentException.class, () -> student.setGrade("Math", Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> student.setGrade("Math", Double.POSITIVE_INFINITY));

        student.setGrade("Math", -0.0);
        assertEquals(0.0, student.getGrade("math"), 1e-9);
        assertEquals("F", student.getLetterGrade());

        student.setGrade("MATH", 95.0);
        assertEquals(1, student.getGrades().size());
        assertEquals(95.0, student.getGrade("Math"), 1e-9);
        assertNull(student.getGrade("NonExistent"));
    }

    @Test
    void encapsulationAndAtomicSetGradesPreventCorruption() {
        Student student = new Student(103, "Rohan Gupta");
        student.setGrade("Math", 88.0);

        Map<String, Double> view = student.getGrades();
        assertThrows(UnsupportedOperationException.class, () -> view.put("Science", 90.0));

        Map<String, Double> partialInvalid = new LinkedHashMap<>();
        partialInvalid.put("Science", 90.0);
        partialInvalid.put("English", 105.0);
        assertThrows(IllegalArgumentException.class, () -> student.setGrades(partialInvalid));

        assertEquals(1, student.getGrades().size());
        assertEquals(88.0, student.getGrade("Math"), 1e-9);
        assertTrue(student.hasGrades());
    }

    @Test
    void weightedGpaDiffersFromUnweightedWhenCreditsVary() {
        Student student = new Student(101, "Aarav Sharma");
        student.setGrade("Math", 88.0);      // B+ = 3.3 (4 cr)
        student.setGrade("Science", 92.0);   // A- = 3.7 (4 cr)
        student.setGrade("English", 79.0);   // C+ = 2.3 (3 cr)
        student.setGrade("Computer", 95.0);  // A  = 4.0 (4 cr)

        Map<String, Double> credits = Map.of(
                "Math", 4.0,
                "Science", 4.0,
                "English", 3.0,
                "Computer", 4.0
        );

        assertEquals(88.50, student.getAverageScore(), 1e-9);
        assertEquals((3.3 + 3.7 + 2.3 + 4.0) / 4.0, student.getCumulativeGpa(), 1e-9);
        assertEquals(15.0, student.getTotalCredits(credits), 1e-9);

        double expectedWeighted = (3.3 * 4.0 + 3.7 * 4.0 + 2.3 * 3.0 + 4.0 * 4.0) / 15.0;
        assertEquals(expectedWeighted, student.getWeightedGpa(credits), 1e-9);
        assertEquals("High Merit", Student.gpaToAcademicStanding(expectedWeighted));
        assertEquals("Dean's Honors", Student.gpaToAcademicStanding(3.81));
        assertEquals("Good Standing", Student.gpaToAcademicStanding(2.50));
        assertEquals("Probation", Student.gpaToAcademicStanding(1.41));
    }
}
