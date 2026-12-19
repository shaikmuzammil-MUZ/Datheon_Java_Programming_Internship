import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Represents a student with validated identity details and course scores.
 * Uses encapsulation and defensive copies to guarantee data integrity.
 */
public class Student {
    public static final double MIN_SCORE = 0.0;
    public static final double MAX_SCORE = 100.0;

    private int id;
    private String name;
    private final Map<String, Double> grades;

    /**
     * Creates a new Student with an empty grade map.
     *
     * @param id   positive unique student identifier
     * @param name non-blank full name of the student
     */
    public Student(int id, String name) {
        this.grades = new LinkedHashMap<>();
        setId(id);
        setName(name);
    }

    /**
     * Creates a new Student with an initial set of course scores.
     *
     * @param id     positive unique student identifier
     * @param name   non-blank full name of the student
     * @param grades initial map of course names to scores (0 to 100)
     */
    public Student(int id, String name, Map<String, Double> grades) {
        this(id, name);
        setGrades(grades);
    }

    public int getId() {
        return id;
    }

    /**
     * Sets the student's ID after validating it is positive.
     *
     * @param id student ID (must be greater than 0)
     */
    public final void setId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("Student ID must be a positive integer.");
        }
        this.id = id;
    }

    public String getName() {
        return name;
    }

    /**
     * Sets the student's name after validating it is non-null and non-blank.
     *
     * @param name student name
     */
    public final void setName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Student name cannot be blank.");
        }
        this.name = name.trim();
    }

    /**
     * Returns an unmodifiable copy of the student's course scores to preserve encapsulation.
     *
     * @return unmodifiable map of course name to score
     */
    public Map<String, Double> getGrades() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(grades));
    }

    /**
     * Replaces all course grades after validating the entire input map atomically.
     *
     * @param newGrades map of course names to numeric scores in [0, 100]
     */
    public final void setGrades(Map<String, Double> newGrades) {
        if (newGrades == null) {
            throw new IllegalArgumentException("Grades map cannot be null.");
        }
        Map<String, Double> validated = new LinkedHashMap<>();
        for (Map.Entry<String, Double> entry : newGrades.entrySet()) {
            String course = validateCourseName(entry.getKey());
            Double rawScore = entry.getValue();
            if (rawScore == null) {
                throw new IllegalArgumentException("Score for course '" + course + "' cannot be null.");
            }
            double score = validateScore(rawScore);
            String existingKey = findCourseKeyIgnoreCase(validated, course);
            validated.put(existingKey != null ? existingKey : course, score);
        }
        this.grades.clear();
        this.grades.putAll(validated);
    }

    /**
     * Records or updates the score for a single course with strict validation.
     * Matches existing course names case-insensitively to prevent duplicate course keys.
     *
     * @param course non-blank course name
     * @param score  score between 0 and 100 inclusive
     */
    public void setGrade(String course, double score) {
        String cleanCourse = validateCourseName(course);
        double validScore = validateScore(score);
        String existingKey = findCourseKeyIgnoreCase(this.grades, cleanCourse);
        this.grades.put(existingKey != null ? existingKey : cleanCourse, validScore);
    }

    /**
     * Looks up a course score case-insensitively.
     *
     * @param course course name
     * @return the score, or null if not recorded for this student
     */
    public Double getGrade(String course) {
        if (course == null || course.trim().isEmpty()) {
            return null;
        }
        String key = findCourseKeyIgnoreCase(this.grades, course.trim());
        return key != null ? this.grades.get(key) : null;
    }

    /**
     * Checks whether this student has at least one recorded course score.
     *
     * @return true if grades are present
     */
    public boolean hasGrades() {
        return !grades.isEmpty();
    }

    /**
     * Computes the arithmetic mean of all recorded course scores (0 to 100).
     *
     * @return average score, or 0.0 if no courses have been graded
     */
    public double getAverageScore() {
        if (grades.isEmpty()) {
            return 0.0;
        }
        double sum = 0.0;
        for (double score : grades.values()) {
            sum += score;
        }
        return sum / grades.size();
    }

    /**
     * Computes the cumulative GPA on a standard 4.0 scale by averaging
     * the grade points earned across all recorded courses (equal weight per course).
     *
     * @return cumulative GPA in [0.0, 4.0], or 0.0 if no courses have been graded
     */
    public double getCumulativeGpa() {
        if (grades.isEmpty()) {
            return 0.0;
        }
        double totalPoints = 0.0;
        for (double score : grades.values()) {
            totalPoints += scoreToGradePoint(score);
        }
        return totalPoints / grades.size();
    }

    /**
     * Computes the credit-weighted cumulative GPA on a 4.0 scale using the provided
     * course credit weights (falling back to {@link Course#DEFAULT_CREDITS} if a course
     * is absent from the credits map).
     *
     * @param courseCredits map of course name to credit hours
     * @return weighted GPA in [0.0, 4.0], or 0.0 if no courses have been graded
     */
    public double getWeightedGpa(Map<String, Double> courseCredits) {
        if (grades.isEmpty()) {
            return 0.0;
        }
        double weightedPoints = 0.0;
        double totalCredits = 0.0;
        for (Map.Entry<String, Double> entry : grades.entrySet()) {
            double credits = resolveCourseCredits(entry.getKey(), courseCredits);
            weightedPoints += scoreToGradePoint(entry.getValue()) * credits;
            totalCredits += credits;
        }
        return totalCredits > 0.0 ? weightedPoints / totalCredits : 0.0;
    }

    /**
     * Computes the total credit hours completed across all recorded courses.
     *
     * @param courseCredits map of course name to credit hours
     * @return sum of credit hours for graded courses
     */
    public double getTotalCredits(Map<String, Double> courseCredits) {
        double total = 0.0;
        for (String course : grades.keySet()) {
            total += resolveCourseCredits(course, courseCredits);
        }
        return total;
    }

    /**
     * Resolves credit hours for a course case-insensitively, defaulting to {@link Course#DEFAULT_CREDITS}.
     *
     * @param course        course name
     * @param courseCredits credit map (may be null)
     * @return validated positive credit hours
     */
    public static double resolveCourseCredits(String course, Map<String, Double> courseCredits) {
        if (courseCredits != null && course != null) {
            String key = findCourseKeyIgnoreCase(courseCredits, course.trim());
            if (key != null) {
                Double value = courseCredits.get(key);
                if (value != null && !Double.isNaN(value) && !Double.isInfinite(value) && value > 0.0) {
                    return value;
                }
            }
        }
        return Course.DEFAULT_CREDITS;
    }

    /**
     * Maps a 4.0 GPA to an academic standing label.
     *
     * @param gpa cumulative or weighted GPA
     * @return academic standing description
     */
    public static String gpaToAcademicStanding(double gpa) {
        if (gpa >= 3.70) {
            return "Dean's Honors";
        } else if (gpa >= 3.30) {
            return "High Merit";
        } else if (gpa >= 2.00) {
            return "Good Standing";
        } else {
            return "Probation";
        }
    }

    /**
     * Returns the overall letter grade corresponding to the student's average score.
     *
     * @return letter grade string, or "N/A" if no courses are recorded
     */
    public String getLetterGrade() {
        if (grades.isEmpty()) {
            return "N/A";
        }
        return scoreToLetterGrade(getAverageScore());
    }

    private static final GradeBand[] GRADE_SCALE = {
            new GradeBand(93.0, "A", 4.0),
            new GradeBand(90.0, "A-", 3.7),
            new GradeBand(87.0, "B+", 3.3),
            new GradeBand(83.0, "B", 3.0),
            new GradeBand(80.0, "B-", 2.7),
            new GradeBand(77.0, "C+", 2.3),
            new GradeBand(73.0, "C", 2.0),
            new GradeBand(70.0, "C-", 1.7),
            new GradeBand(67.0, "D+", 1.3),
            new GradeBand(60.0, "D", 1.0),
            new GradeBand(0.0, "F", 0.0)
    };

    private static final class GradeBand {
        private final double minScore;
        private final String letter;
        private final double gradePoint;

        private GradeBand(double minScore, String letter, double gradePoint) {
            this.minScore = minScore;
            this.letter = letter;
            this.gradePoint = gradePoint;
        }
    }

    /**
     * Converts a 0-100 percentage score to a 4.0-scale grade point.
     *
     * @param score validated score in [0, 100]
     * @return grade point on the 4.0 scale
     */
    public static double scoreToGradePoint(double score) {
        return resolveGradeBand(score).gradePoint;
    }

    /**
     * Converts a 0-100 percentage score to a standard letter grade.
     *
     * @param score validated score in [0, 100]
     * @return letter grade (A through F)
     */
    public static String scoreToLetterGrade(double score) {
        return resolveGradeBand(score).letter;
    }

    private static GradeBand resolveGradeBand(double score) {
        validateScore(score);
        for (GradeBand band : GRADE_SCALE) {
            if (score >= band.minScore) {
                return band;
            }
        }
        return GRADE_SCALE[GRADE_SCALE.length - 1];
    }

    private static String validateCourseName(String course) {
        if (course == null || course.trim().isEmpty()) {
            throw new IllegalArgumentException("Course name cannot be blank.");
        }
        return course.trim();
    }

    private static double validateScore(double score) {
        if (Double.isNaN(score) || Double.isInfinite(score)
                || score < MIN_SCORE || score > MAX_SCORE) {
            throw new IllegalArgumentException(
                    String.format("Score must be between %.0f and %.0f (received: %.2f).",
                            MIN_SCORE, MAX_SCORE, score));
        }
        return score == 0.0 ? 0.0 : score;
    }

    private static String findCourseKeyIgnoreCase(Map<String, Double> map, String target) {
        for (String key : map.keySet()) {
            if (key.equalsIgnoreCase(target)) {
                return key;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return String.format("Student{id=%d, name='%s', avg=%.2f, gpa=%.2f, grade=%s}",
                id, name, getAverageScore(), getCumulativeGpa(), getLetterGrade());
    }
}
