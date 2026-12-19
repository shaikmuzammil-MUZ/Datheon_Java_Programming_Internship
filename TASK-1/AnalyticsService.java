import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Computes statistical summaries, weighted GPA rankings, pass rates,
 * standard deviations, and letter-grade distributions for a student cohort.
 */
public final class AnalyticsService {
    public static final double PASSING_SCORE = 60.0;
    private static final String[] LETTER_BANDS = {
            "A", "A-", "B+", "B", "B-", "C+", "C", "C-", "D+", "D", "F"
    };

    private AnalyticsService() {
    }

    /**
     * Computes comprehensive cohort and per-course analytics.
     *
     * @param students      cohort students
     * @param courses       ordered course names
     * @param courseCredits course name to credit weight map
     * @return computed analytics snapshot
     */
    public static CohortAnalytics analyzeCohort(
            List<Student> students,
            List<String> courses,
            Map<String, Double> courseCredits) {

        Map<String, Integer> distribution = new LinkedHashMap<>();
        for (String band : LETTER_BANDS) {
            distribution.put(band, 0);
        }

        List<Double> gradedAverages = new ArrayList<>();
        List<Double> gradedWeightedGpas = new ArrayList<>();
        List<Student> gradedStudents = new ArrayList<>();
        int passingCount = 0;

        for (Student student : students) {
            if (!student.hasGrades()) {
                continue;
            }
            gradedStudents.add(student);
            double avg = student.getAverageScore();
            double weightedGpa = student.getWeightedGpa(courseCredits);
            String letter = student.getLetterGrade();

            gradedAverages.add(avg);
            gradedWeightedGpas.add(weightedGpa);
            if (avg >= PASSING_SCORE) {
                passingCount++;
            }
            distribution.computeIfPresent(letter, (k, v) -> v + 1);
        }

        double meanScore = gradedAverages.isEmpty() ? 0.0 : computeMean(gradedAverages);
        double medianScore = gradedAverages.isEmpty() ? 0.0 : computeMedian(gradedAverages);
        double stdDevScore = gradedAverages.isEmpty() ? 0.0 : computeStdDev(gradedAverages);
        double meanGpa = gradedWeightedGpas.isEmpty() ? 0.0 : computeMean(gradedWeightedGpas);
        double medianGpa = gradedWeightedGpas.isEmpty() ? 0.0 : computeMedian(gradedWeightedGpas);
        double passRate = gradedStudents.isEmpty() ? 0.0 : (passingCount * 100.0) / gradedStudents.size();

        List<StudentStanding> rankings = computeRankings(gradedStudents, courseCredits);
        List<CourseStats> courseStats = computeCourseStats(students, courses, courseCredits);

        return new CohortAnalytics(
                students.size(),
                gradedStudents.size(),
                passingCount,
                passRate,
                meanScore,
                medianScore,
                stdDevScore,
                meanGpa,
                medianGpa,
                Collections.unmodifiableMap(distribution),
                Collections.unmodifiableList(courseStats),
                Collections.unmodifiableList(rankings));
    }

    private static List<StudentStanding> computeRankings(
            List<Student> gradedStudents,
            Map<String, Double> courseCredits) {

        List<Student> sorted = new ArrayList<>(gradedStudents);
        sorted.sort(Comparator
                .comparingDouble((Student s) -> s.getWeightedGpa(courseCredits)).reversed()
                .thenComparing(Comparator.comparingDouble(Student::getAverageScore).reversed())
                .thenComparingInt(Student::getId));

        List<StudentStanding> standings = new ArrayList<>();
        int currentRank = 0;
        double prevGpa = -1.0;
        double prevAvg = -1.0;

        for (int i = 0; i < sorted.size(); i++) {
            Student s = sorted.get(i);
            double wGpa = s.getWeightedGpa(courseCredits);
            double avg = s.getAverageScore();
            if (i == 0 || Math.abs(wGpa - prevGpa) > 1e-9 || Math.abs(avg - prevAvg) > 1e-9) {
                currentRank = i + 1;
            }
            prevGpa = wGpa;
            prevAvg = avg;

            standings.add(new StudentStanding(
                    currentRank,
                    s,
                    avg,
                    wGpa,
                    s.getCumulativeGpa(),
                    s.getTotalCredits(courseCredits),
                    s.getLetterGrade(),
                    Student.gpaToAcademicStanding(wGpa)));
        }
        return standings;
    }

    private static List<CourseStats> computeCourseStats(
            List<Student> students,
            List<String> courses,
            Map<String, Double> courseCredits) {

        List<CourseStats> list = new ArrayList<>();
        for (String course : courses) {
            List<Double> scores = new ArrayList<>();
            int passing = 0;
            for (Student student : students) {
                Double score = student.getGrade(course);
                if (score != null) {
                    scores.add(score);
                    if (score >= PASSING_SCORE) {
                        passing++;
                    }
                }
            }
            double credits = Student.resolveCourseCredits(course, courseCredits);
            if (scores.isEmpty()) {
                list.add(new CourseStats(course, credits, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
                continue;
            }
            list.add(new CourseStats(
                    course,
                    credits,
                    scores.size(),
                    computeMean(scores),
                    computeMedian(scores),
                    computeStdDev(scores),
                    Collections.min(scores),
                    Collections.max(scores),
                    (passing * 100.0) / scores.size()));
        }
        return list;
    }

    /**
     * Computes the arithmetic mean of a non-empty list of numbers.
     *
     * @param values numeric values
     * @return arithmetic mean
     */
    public static double computeMean(List<Double> values) {
        validateNonEmpty(values, "mean");
        double sum = 0.0;
        for (double v : values) {
            sum += v;
        }
        return sum / values.size();
    }

    /**
     * Computes the statistical median of a non-empty list of numbers without mutating input.
     *
     * @param values numeric values
     * @return median value
     */
    public static double computeMedian(List<Double> values) {
        validateNonEmpty(values, "median");
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int size = sorted.size();
        if (size % 2 == 1) {
            return sorted.get(size / 2);
        }
        return (sorted.get(size / 2 - 1) + sorted.get(size / 2)) / 2.0;
    }

    /**
     * Computes the population standard deviation of a non-empty list of numbers.
     *
     * @param values numeric values
     * @return standard deviation
     */
    public static double computeStdDev(List<Double> values) {
        validateNonEmpty(values, "standard deviation");
        double mean = computeMean(values);
        double sqSum = 0.0;
        for (double v : values) {
            double diff = v - mean;
            sqSum += diff * diff;
        }
        return Math.sqrt(sqSum / values.size());
    }

    private static void validateNonEmpty(List<Double> values, String metric) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("Cannot compute " + metric + " of an empty dataset.");
        }
    }

    /**
     * Aggregated analytics snapshot for the cohort.
     */
    public static final class CohortAnalytics {
        public final int totalStudents;
        public final int gradedStudents;
        public final int passingStudents;
        public final double passRatePercent;
        public final double meanScore;
        public final double medianScore;
        public final double stdDevScore;
        public final double meanWeightedGpa;
        public final double medianWeightedGpa;
        public final Map<String, Integer> gradeDistribution;
        public final List<CourseStats> courseStats;
        public final List<StudentStanding> rankings;

        private CohortAnalytics(
                int totalStudents,
                int gradedStudents,
                int passingStudents,
                double passRatePercent,
                double meanScore,
                double medianScore,
                double stdDevScore,
                double meanWeightedGpa,
                double medianWeightedGpa,
                Map<String, Integer> gradeDistribution,
                List<CourseStats> courseStats,
                List<StudentStanding> rankings) {
            this.totalStudents = totalStudents;
            this.gradedStudents = gradedStudents;
            this.passingStudents = passingStudents;
            this.passRatePercent = passRatePercent;
            this.meanScore = meanScore;
            this.medianScore = medianScore;
            this.stdDevScore = stdDevScore;
            this.meanWeightedGpa = meanWeightedGpa;
            this.medianWeightedGpa = medianWeightedGpa;
            this.gradeDistribution = gradeDistribution;
            this.courseStats = courseStats;
            this.rankings = rankings;
        }

        public StudentStanding findStandingByStudentId(int studentId) {
            for (StudentStanding standing : rankings) {
                if (standing.student.getId() == studentId) {
                    return standing;
                }
            }
            return null;
        }
    }

    /**
     * Per-course statistical summary.
     */
    public static final class CourseStats {
        public final String course;
        public final double credits;
        public final int count;
        public final double mean;
        public final double median;
        public final double stdDev;
        public final double min;
        public final double max;
        public final double passRatePercent;

        private CourseStats(
                String course,
                double credits,
                int count,
                double mean,
                double median,
                double stdDev,
                double min,
                double max,
                double passRatePercent) {
            this.course = course;
            this.credits = credits;
            this.count = count;
            this.mean = mean;
            this.median = median;
            this.stdDev = stdDev;
            this.min = min;
            this.max = max;
            this.passRatePercent = passRatePercent;
        }
    }

    /**
     * Ranked student performance summary.
     */
    public static final class StudentStanding {
        public final int rank;
        public final Student student;
        public final double averageScore;
        public final double weightedGpa;
        public final double unweightedGpa;
        public final double totalCredits;
        public final String letterGrade;
        public final String academicStanding;

        private StudentStanding(
                int rank,
                Student student,
                double averageScore,
                double weightedGpa,
                double unweightedGpa,
                double totalCredits,
                String letterGrade,
                String academicStanding) {
            this.rank = rank;
            this.student = student;
            this.averageScore = averageScore;
            this.weightedGpa = weightedGpa;
            this.unweightedGpa = unweightedGpa;
            this.totalCredits = totalCredits;
            this.letterGrade = letterGrade;
            this.academicStanding = academicStanding;
        }
    }
}
