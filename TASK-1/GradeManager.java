import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;

/**
 * Core cohort manager and console/desktop entry point supporting SQLite auto-saving,
 * role-based login (Admin/Teacher), course credit weighted GPA, RFC-4180 CSV import/export,
 * and advanced analytics.
 */
public class GradeManager {
    public static final String DEFAULT_DB_FILE = "grade_manager.db";
    public static final String DEFAULT_CSV_FILE = "sample_student_grades.csv";
    public static final String DEFAULT_EXPORT_CSV = "report_cards_export.csv";
    private static final String CANCEL_KEYWORD = "cancel";

    private final ArrayList<Student> students;
    private final LinkedHashMap<String, Double> courseCredits;
    private final List<User> users;
    private final DatabaseManager db;
    private final Scanner scanner;
    private final PrintStream out;
    private User currentUser;

    /**
     * Creates a GradeManager backed by {@code grade_manager.db} and standard console I/O.
     */
    public GradeManager() {
        this(Paths.get(DEFAULT_DB_FILE), Paths.get(DEFAULT_CSV_FILE), new Scanner(System.in), System.out);
    }

    /**
     * Creates a GradeManager backed by a specified SQLite database and console I/O.
     *
     * @param dbPath     SQLite database file path
     * @param starterCsv optional starter CSV file to seed when database is empty
     * @param scanner    input scanner
     * @param out        output stream
     */
    public GradeManager(Path dbPath, Path starterCsv, Scanner scanner, PrintStream out) {
        if (dbPath == null || scanner == null || out == null) {
            throw new IllegalArgumentException("Database path, scanner, and output stream must not be null.");
        }
        this.students = new ArrayList<>();
        this.courseCredits = new LinkedHashMap<>();
        this.users = new ArrayList<>();
        this.db = new DatabaseManager(dbPath);
        this.scanner = scanner;
        this.out = out;

        this.db.initialize(starterCsv);
        reloadFromDatabase();
    }

    public static void main(String[] args) {
        boolean cliRequested = false;
        Path dbPath = Paths.get(DEFAULT_DB_FILE);
        Path starterCsv = Paths.get(DEFAULT_CSV_FILE);

        if (args != null) {
            for (String arg : args) {
                if (arg == null || arg.trim().isEmpty()) {
                    continue;
                }
                String trimmed = arg.trim();
                if (trimmed.equalsIgnoreCase("--cli") || trimmed.equalsIgnoreCase("--console")) {
                    cliRequested = true;
                } else if (trimmed.startsWith("--db=")) {
                    dbPath = Paths.get(trimmed.substring("--db=".length()).trim());
                } else if (trimmed.toLowerCase(Locale.ROOT).endsWith(".csv")) {
                    starterCsv = Paths.get(trimmed);
                }
            }
        }

        GradeManager manager = new GradeManager(dbPath, starterCsv, new Scanner(System.in), System.out);
        if (cliRequested || GraphicsEnvironment.isHeadless()) {
            manager.runCliSession();
        } else {
            GradeManagerGUI.launch(manager);
        }
    }

    /**
     * Reloads students, courses/credits, and users from SQLite into memory.
     */
    public final void reloadFromDatabase() {
        this.students.clear();
        this.courseCredits.clear();
        this.users.clear();

        this.courseCredits.putAll(db.loadAllCourses());
        this.students.addAll(db.loadAllStudents());
        this.users.addAll(db.loadAllUsers());
    }

    /**
     * Authenticates a user and activates their role-based session.
     *
     * @param username username
     * @param password plaintext password
     * @return authenticated User, or null if credentials are invalid
     */
    public User login(String username, String password) {
        User matched = AuthService.authenticate(username, password, users);
        if (matched != null) {
            this.currentUser = matched;
        }
        return matched;
    }

    /**
     * Clears the active authenticated user session.
     */
    public void logout() {
        this.currentUser = null;
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public Path getDatabasePath() {
        return db.getDbPath();
    }

    private void requireRole(User.Role... allowedRoles) {
        if (currentUser == null) {
            throw new SecurityException("Authentication required. Please log in first.");
        }
        for (User.Role role : allowedRoles) {
            if (currentUser.getRole() == role) {
                return;
            }
        }
        throw new SecurityException(
                "Permission denied: role " + currentUser.getRole() + " cannot perform this operation.");
    }

    /**
     * Returns an unmodifiable view of the managed student cohort (ADMIN or TEACHER).
     *
     * @return unmodifiable list of students
     */
    public List<Student> getStudents() {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        return Collections.unmodifiableList(students);
    }

    /**
     * Returns an unmodifiable ordered map of course names to credit weights.
     *
     * @return unmodifiable map of course credits
     */
    public Map<String, Double> getCourseCredits() {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        return Collections.unmodifiableMap(new LinkedHashMap<>(courseCredits));
    }

    /**
     * Returns registered users (ADMIN only).
     *
     * @return unmodifiable list of users
     */
    public List<User> getUsers() {
        requireRole(User.Role.ADMIN);
        return Collections.unmodifiableList(users);
    }

    /**
     * Finds a student in the cohort by ID.
     *
     * @param id student ID
     * @return matching Student, or null if not found
     */
    public Student findStudentById(int id) {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        return findStudentByIdInternal(id);
    }

    private Student findStudentByIdInternal(int id) {
        for (Student student : students) {
            if (student.getId() == id) {
                return student;
            }
        }
        return null;
    }

    /**
     * Registers a validated student with duplicate ID prevention and auto-saves to SQLite (ADMIN only).
     *
     * @param student validated student record
     */
    public void addStudent(Student student) {
        requireRole(User.Role.ADMIN);
        if (student == null) {
            throw new IllegalArgumentException("Student cannot be null.");
        }
        if (findStudentByIdInternal(student.getId()) != null) {
            throw new IllegalArgumentException(
                    "A student with ID " + student.getId() + " is already registered.");
        }
        db.insertStudent(student);
        reloadFromDatabase();
    }

    /**
     * Deletes a student and their grades from memory and SQLite (ADMIN only).
     *
     * @param studentId student ID to remove
     * @return true if removed
     */
    public boolean deleteStudent(int studentId) {
        requireRole(User.Role.ADMIN);
        boolean deleted = db.deleteStudent(studentId);
        if (deleted) {
            reloadFromDatabase();
        }
        return deleted;
    }

    /**
     * Creates or updates a course credit weight and auto-saves to SQLite (ADMIN only).
     *
     * @param courseName non-blank course name
     * @param credits    credit hours in [0.5, 20.0]
     */
    public void setCourseCredits(String courseName, double credits) {
        requireRole(User.Role.ADMIN);
        Course validated = new Course(courseName, credits);
        String canonical = findCourseIgnoreCase(courseCredits.keySet(), validated.getName());
        String target = canonical != null ? canonical : validated.getName();
        db.upsertCourse(target, validated.getCredits());
        reloadFromDatabase();
    }

    /**
     * Records or updates a course score for a student and auto-saves to SQLite (ADMIN or TEACHER).
     *
     * @param studentId student ID
     * @param course    course name
     * @param score     score in [0, 100]
     */
    public void recordMark(int studentId, String course, double score) {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        Student student = findStudentByIdInternal(studentId);
        if (student == null) {
            throw new IllegalArgumentException("No student found with ID " + studentId + ".");
        }
        String canonical = (course != null)
                ? findCourseIgnoreCase(new LinkedHashSet<>(collectAllCourses()), course.trim())
                : null;
        String targetCourse = canonical != null ? canonical : course;
        student.setGrade(targetCourse, score);
        String savedKey = findCourseIgnoreCase(student.getGrades().keySet(), targetCourse);
        String finalCourse = savedKey != null ? savedKey : targetCourse.trim();
        db.upsertGrade(studentId, finalCourse, student.getGrade(finalCourse));
        reloadFromDatabase();
    }

    /**
     * Creates a new user account and auto-saves to SQLite (ADMIN only).
     *
     * @param username    login name
     * @param displayName display name
     * @param password    raw password
     * @param role        user role
     * @return created User
     */
    public User createUser(String username, String displayName, String password, User.Role role) {
        requireRole(User.Role.ADMIN);
        if (username != null) {
            for (User existing : users) {
                if (existing.getUsername().equalsIgnoreCase(username.trim())) {
                    throw new IllegalArgumentException("Username '" + username.trim() + "' already exists.");
                }
            }
        }
        User created = AuthService.createUser(username, displayName, password, role);
        db.insertUser(created);
        reloadFromDatabase();
        return created;
    }

    /**
     * Imports students from an RFC-4180 CSV file and auto-saves valid records to SQLite (ADMIN only).
     *
     * @param csvPath path to CSV file
     * @return import summary including warnings
     * @throws IOException if file reading fails
     */
    public CsvService.CsvImportData importFromCsv(Path csvPath) throws IOException {
        requireRole(User.Role.ADMIN);
        CsvService.CsvImportData result = CsvService.parseStudentCsv(
                csvPath,
                id -> findStudentByIdInternal(id) != null);
        if (!result.students.isEmpty() || !result.courseCredits.isEmpty()) {
            db.importBatch(result.students, result.courseCredits);
            reloadFromDatabase();
        }
        return result;
    }

    /**
     * Exports cohort academic report cards to an RFC-4180 CSV file (ADMIN or TEACHER).
     *
     * @param outputPath destination CSV file
     * @throws IOException if writing fails
     */
    public void exportReportCards(Path outputPath) throws IOException {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        List<String> courses = collectAllCourses();
        AnalyticsService.CohortAnalytics analytics = getCohortAnalytics();
        CsvService.exportReportCards(outputPath, students, courses, courseCredits, analytics);
    }

    /**
     * Computes full cohort analytics and weighted GPA rankings (ADMIN or TEACHER).
     *
     * @return cohort analytics snapshot
     */
    public AnalyticsService.CohortAnalytics getCohortAnalytics() {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        return AnalyticsService.analyzeCohort(students, collectAllCourses(), courseCredits);
    }

    /**
     * Returns an ordered list of all known course names across configured credits and student grades.
     *
     * @return ordered list of course names
     */
    public List<String> collectAllCourses() {
        Set<String> courses = new LinkedHashSet<>(courseCredits.keySet());
        for (Student student : students) {
            for (String course : student.getGrades().keySet()) {
                if (findCourseIgnoreCase(courses, course) == null) {
                    courses.add(course);
                }
            }
        }
        return new ArrayList<>(courses);
    }

    /**
     * Computes arithmetic mean using {@link AnalyticsService#computeMean(List)}.
     */
    public static double computeMean(List<Double> values) {
        return AnalyticsService.computeMean(values);
    }

    /**
     * Computes statistical median using {@link AnalyticsService#computeMedian(List)}.
     */
    public static double computeMedian(List<Double> values) {
        return AnalyticsService.computeMedian(values);
    }

    // ==================== Console (CLI) Mode ====================

    /**
     * Runs CLI authentication and the interactive console menu loop.
     */
    public void runCliSession() {
        out.println("Database connected: " + db.getDbPath().toAbsolutePath()
                + " (" + students.size() + " student(s) loaded)");
        while (true) {
            if (currentUser == null && !promptCliLogin()) {
                out.println("Goodbye!");
                return;
            }
            boolean switchUser = run();
            if (!switchUser) {
                return;
            }
        }
    }

    private boolean promptCliLogin() {
        out.println("\n====================================================");
        out.println("                 SYSTEM LOGIN                       ");
        out.println("====================================================");
        out.println("  Demo accounts: admin / admin123  |  teacher / teacher123");
        out.println("  Type 'exit' as username to quit.");

        while (true) {
            String username = readLine("Username: ");
            if (username == null) {
                return false;
            }
            String trimmedUser = username.trim();
            if (trimmedUser.equalsIgnoreCase("exit")) {
                return false;
            }
            String password = readLine("Password: ");
            if (password == null) {
                return false;
            }
            User loggedIn = login(trimmedUser, password);
            if (loggedIn != null) {
                out.println("Signed in as " + loggedIn.getDisplayName() + " [" + loggedIn.getRole() + "].");
                return true;
            }
            out.println("Invalid username or password. Please try again.");
        }
    }

    /**
     * Runs the interactive console menu loop for an authenticated user.
     *
     * @return true if user chose to switch account/logout, false if exiting
     */
    public boolean run() {
        if (currentUser == null) {
            throw new SecurityException("Cannot run console menu without an authenticated user.");
        }
        while (true) {
            printMenu();
            Integer choice = readMenuChoice(0, 10);
            if (choice == null) {
                out.println("\nInput stream closed. Exiting Grade Manager.");
                return false;
            }

            try {
                switch (choice) {
                    case 1:
                        handleAddStudent();
                        break;
                    case 2:
                        handleRecordMarks();
                        break;
                    case 3:
                        out.println(formatClassStatsText());
                        break;
                    case 4:
                        out.println(formatCohortReportCardText());
                        break;
                    case 5:
                        handleViewStudentTranscript();
                        break;
                    case 6:
                        handleImportCsv();
                        break;
                    case 7:
                        handleExportCsv();
                        break;
                    case 8:
                        handleManageCourses();
                        break;
                    case 9:
                        handleManageUsers();
                        break;
                    case 10:
                        logout();
                        out.println("Signed out.");
                        return true;
                    case 0:
                        out.println("Goodbye!");
                        return false;
                    default:
                        out.println("Invalid option. Please select 0 through 10.");
                        break;
                }
            } catch (SecurityException ex) {
                out.println("\n[Access Denied] " + ex.getMessage());
            } catch (RuntimeException ex) {
                out.println("\n[Error] " + ex.getMessage());
            }
        }
    }

    private void printMenu() {
        out.println();
        out.println("====================================================");
        out.println("         ACADEMIC GRADE MANAGEMENT SYSTEM           ");
        out.println(String.format("  User: %-24s Role: %-10s",
                currentUser.getDisplayName(), currentUser.getRole()));
        out.println("====================================================");
        out.println("  (1) Add Student [Admin]");
        out.println("  (2) Record Marks [Admin/Teacher]");
        out.println("  (3) Compute Class Average, Median & Analytics");
        out.println("  (4) Generate Report Cards");
        out.println("  (5) View Individual Student Grade Sheet");
        out.println("  (6) Load Dataset from CSV [Admin]");
        out.println("  (7) Export Report Cards to CSV");
        out.println("  (8) View / Manage Course Credits [Admin to Edit]");
        out.println("  (9) Manage Users [Admin]");
        out.println(" (10) Switch User / Logout");
        out.println("  (0) Exit");
        out.println("----------------------------------------------------");
    }

    private void handleAddStudent() {
        requireRole(User.Role.ADMIN);
        out.println("\n--- Add New Student (type 'cancel' at any prompt to return) ---");
        Integer id = readNewUniqueStudentId();
        if (id == null) {
            out.println("Add student cancelled.");
            return;
        }
        String name = readNonBlankString("Enter Student Name: ");
        if (name == null) {
            out.println("Add student cancelled.");
            return;
        }

        Student student = new Student(id, name);
        addStudent(student);
        out.println("Registered and saved student to SQLite: " + student.getId() + " - " + student.getName());

        Boolean recordNow = readYesNo("Record initial course marks now? (y/n): ");
        if (Boolean.TRUE.equals(recordNow)) {
            promptAndRecordCoursesForStudent(findStudentByIdInternal(id));
        }
    }

    private void handleRecordMarks() {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        if (students.isEmpty()) {
            out.println("\nNo students registered yet.");
            return;
        }
        out.println("\n--- Record / Update Course Marks ---");
        printCompactStudentDirectory();

        Student student = promptExistingStudent();
        if (student == null) {
            return;
        }
        promptAndRecordCoursesForStudent(student);
    }

    private void promptAndRecordCoursesForStudent(Student student) {
        List<String> knownCourses = collectAllCourses();
        if (!knownCourses.isEmpty()) {
            out.println("Known cohort courses: " + String.join(", ", knownCourses));
        }
        if (student.hasGrades()) {
            out.println("Current grades for " + student.getName() + ": " + formatGradesSummary(student));
        }

        while (true) {
            String courseInput = readLine("Enter course name (or 'done' to finish): ");
            if (courseInput == null) {
                return;
            }
            String course = courseInput.trim();
            if (course.equalsIgnoreCase("done") || course.equalsIgnoreCase(CANCEL_KEYWORD)) {
                break;
            }
            if (course.isEmpty()) {
                out.println("Course name cannot be blank. Please try again.");
                continue;
            }

            String canonicalCourse = findCourseIgnoreCase(new LinkedHashSet<>(collectAllCourses()), course);
            String targetCourse = canonicalCourse != null ? canonicalCourse : course;

            Double score = readValidScore("Enter score for " + targetCourse + " (0 - 100): ");
            if (score == null) {
                break;
            }

            try {
                recordMark(student.getId(), targetCourse, score);
                Student refreshed = findStudentByIdInternal(student.getId());
                double wGpa = refreshed.getWeightedGpa(courseCredits);
                out.println(String.format("Saved %s = %.2f (%s) to SQLite. Updated Avg: %.2f%% | Weighted GPA: %.2f",
                        targetCourse, score, Student.scoreToLetterGrade(score),
                        refreshed.getAverageScore(), wGpa));
                student = refreshed;
            } catch (IllegalArgumentException ex) {
                out.println("Validation error: " + ex.getMessage());
            }

            Boolean more = readYesNo("Record another course for " + student.getName() + "? (y/n): ");
            if (!Boolean.TRUE.equals(more)) {
                break;
            }
        }
    }

    /**
     * Formats class average, median, standard deviation, grade distribution, and per-course analytics.
     *
     * @return formatted analytics text
     */
    public String formatClassStatsText() {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        if (students.isEmpty()) {
            return "\nNo students registered yet.";
        }
        AnalyticsService.CohortAnalytics analytics = getCohortAnalytics();
        if (analytics.gradedStudents == 0) {
            return "\nNo course marks have been recorded for any student yet.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("\n================================================================================\n");
        sb.append("                 CLASS AVERAGE, MEDIAN & ANALYTICS SUMMARY                      \n");
        sb.append("================================================================================\n");
        sb.append(String.format("Total Registered Students : %d%n", analytics.totalStudents));
        sb.append(String.format("Students with Grades      : %d%n", analytics.gradedStudents));
        sb.append(String.format("Pass Rate (>= 60%%)        : %.1f%% (%d/%d)%n",
                analytics.passRatePercent, analytics.passingStudents, analytics.gradedStudents));
        sb.append(String.format("Class Average Score       : %.2f%%%n", analytics.meanScore));
        sb.append(String.format("Class Median Score        : %.2f%%%n", analytics.medianScore));
        sb.append(String.format("Class Std Deviation       : %.2f%%%n", analytics.stdDevScore));
        sb.append(String.format("Mean Weighted GPA (4.0)   : %.2f%n", analytics.meanWeightedGpa));
        sb.append(String.format("Median Weighted GPA (4.0) : %.2f%n", analytics.medianWeightedGpa));

        if (!analytics.courseStats.isEmpty()) {
            int courseColWidth = Math.max(12, maxCourseNameLength(collectAllCourses()) + 2);
            String rowFmt = "%-" + courseColWidth + "s | %7s | %5s | %8s | %8s | %7s | %7s | %7s | %7s";
            String header = String.format(rowFmt,
                    "Course", "Credits", "Count", "Average", "Median", "StdDev", "Min", "Max", "Pass %");
            String divider = repeat("-", header.length());

            sb.append("\nPer-Course Breakdown:\n");
            sb.append(divider).append('\n');
            sb.append(header).append('\n');
            sb.append(divider).append('\n');
            for (AnalyticsService.CourseStats cs : analytics.courseStats) {
                if (cs.count == 0) {
                    sb.append(String.format(rowFmt,
                            cs.course,
                            String.format("%.1f", cs.credits),
                            0, "-", "-", "-", "-", "-", "-")).append('\n');
                } else {
                    sb.append(String.format(rowFmt,
                            cs.course,
                            String.format("%.1f", cs.credits),
                            cs.count,
                            String.format("%.2f", cs.mean),
                            String.format("%.2f", cs.median),
                            String.format("%.2f", cs.stdDev),
                            String.format("%.2f", cs.min),
                            String.format("%.2f", cs.max),
                            String.format("%.1f%%", cs.passRatePercent))).append('\n');
                }
            }
            sb.append(divider).append('\n');
        }

        sb.append("\nOverall Letter Grade Distribution:\n");
        for (Map.Entry<String, Integer> entry : analytics.gradeDistribution.entrySet()) {
            if (entry.getValue() > 0) {
                sb.append(String.format("  %-3s : %d  %s%n",
                        entry.getKey(), entry.getValue(), repeat("#", entry.getValue() * 3)));
            }
        }
        return sb.toString();
    }

    /**
     * Formats the full tabular cohort academic grade sheet using {@code String.format()}.
     *
     * @return formatted report card table
     */
    public String formatCohortReportCardText() {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        if (students.isEmpty()) {
            return "\nNo students registered yet.";
        }

        List<String> courses = collectAllCourses();
        AnalyticsService.CohortAnalytics analytics = getCohortAnalytics();
        int idWidth = Math.max(4, maxIdLength() + 1);
        int nameWidth = Math.max(14, maxNameLength() + 2);

        List<String> courseHeaders = new ArrayList<>();
        List<Integer> courseWidths = new ArrayList<>();
        for (String course : courses) {
            double credits = Student.resolveCourseCredits(course, courseCredits);
            String header = String.format("%s(%.0fcr)", course, credits);
            if (credits % 1.0 != 0.0) {
                header = String.format("%s(%.1fcr)", course, credits);
            }
            courseHeaders.add(header);
            courseWidths.add(Math.max(9, header.length() + 1));
        }

        StringBuilder headerBuilder = new StringBuilder();
        headerBuilder.append(String.format("%4s | %-" + idWidth + "s | %-" + nameWidth + "s",
                "Rank", "ID", "Student Name"));
        for (int i = 0; i < courses.size(); i++) {
            headerBuilder.append(String.format(" | %" + courseWidths.get(i) + "s", courseHeaders.get(i)));
        }
        headerBuilder.append(String.format(" | %7s | %8s | %6s | %5s | %-13s",
                "Credits", "Avg (%)", "W-GPA", "Grade", "Standing"));

        String headerLine = headerBuilder.toString();
        String border = repeat("=", headerLine.length());
        String divider = repeat("-", headerLine.length());

        StringBuilder sb = new StringBuilder();
        sb.append('\n').append(border).append('\n');
        sb.append(centerText("TABULAR ACADEMIC GRADE SHEET (WEIGHTED GPA REPORT CARDS)", headerLine.length()))
                .append('\n');
        sb.append(border).append('\n');
        sb.append(headerLine).append('\n');
        sb.append(divider).append('\n');

        for (Student student : students) {
            AnalyticsService.StudentStanding standing = analytics.findStandingByStudentId(student.getId());
            StringBuilder row = new StringBuilder();
            row.append(String.format("%4s | %-" + idWidth + "d | %-" + nameWidth + "s",
                    standing != null ? "#" + standing.rank : "-",
                    student.getId(),
                    student.getName()));

            for (int i = 0; i < courses.size(); i++) {
                Double score = student.getGrade(courses.get(i));
                String cell = (score != null) ? String.format("%.2f", score) : "-";
                row.append(String.format(" | %" + courseWidths.get(i) + "s", cell));
            }

            if (student.hasGrades()) {
                double credits = student.getTotalCredits(courseCredits);
                double avg = student.getAverageScore();
                double wGpa = student.getWeightedGpa(courseCredits);
                row.append(String.format(" | %7.1f | %8.2f | %6.2f | %-5s | %-13s",
                        credits, avg, wGpa, student.getLetterGrade(), Student.gpaToAcademicStanding(wGpa)));
            } else {
                row.append(String.format(" | %7s | %8s | %6s | %-5s | %-13s",
                        "0.0", "-", "-", "N/A", "No Grades"));
            }
            sb.append(row).append('\n');
        }

        sb.append(border).append('\n');
        if (analytics.gradedStudents > 0) {
            sb.append(String.format(
                    "Cohort Summary -> Graded: %d/%d | Class Avg: %.2f%% | Class Median: %.2f%% | Mean W-GPA: %.2f | Pass: %.1f%%%n",
                    analytics.gradedStudents, analytics.totalStudents,
                    analytics.meanScore, analytics.medianScore, analytics.meanWeightedGpa, analytics.passRatePercent));
            if (!analytics.rankings.isEmpty()) {
                AnalyticsService.StudentStanding top = analytics.rankings.get(0);
                sb.append(String.format("Top Performer  -> %s (ID %d) | Avg: %.2f%% | Weighted GPA: %.2f (%s)%n",
                        top.student.getName(), top.student.getId(),
                        top.averageScore, top.weightedGpa, top.letterGrade));
            }
        } else {
            sb.append("Cohort Summary -> No course scores recorded yet.\n");
        }
        sb.append("Weighted GPA   -> sum(gradePoint * courseCredits) / sum(courseCredits) [4.0 Scale]\n");
        return sb.toString();
    }

    /**
     * Formats an itemized report card for an individual student.
     *
     * @param student target student
     * @return formatted transcript text
     */
    public String formatStudentTranscriptText(Student student) {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        AnalyticsService.CohortAnalytics analytics = getCohortAnalytics();
        AnalyticsService.StudentStanding standing = analytics.findStandingByStudentId(student.getId());

        StringBuilder sb = new StringBuilder();
        sb.append('\n');
        sb.append("====================================================================\n");
        sb.append(String.format("ACADEMIC REPORT CARD | ID: %-6d | %s%n",
                student.getId(), student.getName()));
        sb.append("====================================================================\n");

        Map<String, Double> grades = student.getGrades();
        if (grades.isEmpty()) {
            sb.append("No course scores recorded for this student yet.\n");
            sb.append("====================================================================\n");
            return sb.toString();
        }

        int courseWidth = Math.max(14, maxCourseNameLength(new ArrayList<>(grades.keySet())) + 2);
        String rowFmt = "%-" + courseWidth + "s | %7s | %8s | %6s | %9s | %11s";
        String header = String.format(rowFmt,
                "Course", "Credits", "Score", "Letter", "Grade Pts", "Weighted");
        String divider = repeat("-", header.length());

        sb.append(header).append('\n');
        sb.append(divider).append('\n');
        for (Map.Entry<String, Double> entry : grades.entrySet()) {
            double score = entry.getValue();
            double credits = Student.resolveCourseCredits(entry.getKey(), courseCredits);
            double gp = Student.scoreToGradePoint(score);
            sb.append(String.format(rowFmt,
                    entry.getKey(),
                    String.format("%.1f", credits),
                    String.format("%.2f", score),
                    Student.scoreToLetterGrade(score),
                    String.format("%.2f", gp),
                    String.format("%.2f", gp * credits))).append('\n');
        }
        sb.append(divider).append('\n');
        double weightedGpa = student.getWeightedGpa(courseCredits);
        sb.append(String.format("Total Credits    : %.1f%n", student.getTotalCredits(courseCredits)));
        sb.append(String.format("Average Score    : %.2f%%%n", student.getAverageScore()));
        sb.append(String.format("Weighted GPA     : %.2f / 4.00%n", weightedGpa));
        sb.append(String.format("Unweighted GPA   : %.2f / 4.00%n", student.getCumulativeGpa()));
        sb.append(String.format("Overall Grade    : %s (%s)%n",
                student.getLetterGrade(), Student.gpaToAcademicStanding(weightedGpa)));
        if (standing != null) {
            sb.append(String.format("Class Rank       : #%d of %d%n",
                    standing.rank, analytics.gradedStudents));
        }
        sb.append("====================================================================\n");
        return sb.toString();
    }

    private void handleViewStudentTranscript() {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        if (students.isEmpty()) {
            out.println("\nNo students registered yet.");
            return;
        }
        out.println("\n--- Individual Student Grade Sheet ---");
        printCompactStudentDirectory();
        Student student = promptExistingStudent();
        if (student == null) {
            return;
        }
        out.println(formatStudentTranscriptText(student));
    }

    private void handleImportCsv() {
        requireRole(User.Role.ADMIN);
        String rawPath = readLine("\nEnter CSV file path [default: " + DEFAULT_CSV_FILE + "]: ");
        if (rawPath == null) {
            return;
        }
        String trimmed = rawPath.trim();
        if (trimmed.equalsIgnoreCase(CANCEL_KEYWORD)) {
            out.println("CSV import cancelled.");
            return;
        }
        Path csvPath = Paths.get(trimmed.isEmpty() ? DEFAULT_CSV_FILE : trimmed);
        if (!Files.exists(csvPath)) {
            out.println("File not found: " + csvPath.toAbsolutePath());
            return;
        }
        try {
            CsvService.CsvImportData result = importFromCsv(csvPath);
            for (String warning : result.warnings) {
                out.println("Warning -> " + warning);
            }
            out.println(String.format("Import complete (auto-saved to SQLite): %d added, %d skipped.",
                    result.students.size(), result.skippedCount));
        } catch (IOException | IllegalArgumentException ex) {
            out.println("Import failed: " + ex.getMessage());
        }
    }

    private void handleExportCsv() {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        if (students.isEmpty()) {
            out.println("\nNo students registered to export.");
            return;
        }
        String rawPath = readLine("\nEnter export CSV file path [default: " + DEFAULT_EXPORT_CSV + "]: ");
        if (rawPath == null) {
            return;
        }
        String trimmed = rawPath.trim();
        if (trimmed.equalsIgnoreCase(CANCEL_KEYWORD)) {
            out.println("CSV export cancelled.");
            return;
        }
        Path outputPath = Paths.get(trimmed.isEmpty() ? DEFAULT_EXPORT_CSV : trimmed);
        try {
            exportReportCards(outputPath);
            out.println("Exported tabular report cards to: " + outputPath.toAbsolutePath());
        } catch (IOException ex) {
            out.println("Export failed: " + ex.getMessage());
        }
    }

    private void handleManageCourses() {
        requireRole(User.Role.ADMIN, User.Role.TEACHER);
        out.println("\n--- Courses & Credit Weights ---");
        for (Map.Entry<String, Double> entry : courseCredits.entrySet()) {
            out.println(String.format("  %-18s : %.1f credit(s)", entry.getKey(), entry.getValue()));
        }
        if (!currentUser.isAdmin()) {
            out.println("(Only Admin users can modify course credit weights.)");
            return;
        }
        Boolean edit = readYesNo("Add or update a course credit weight? (y/n): ");
        if (!Boolean.TRUE.equals(edit)) {
            return;
        }
        String course = readNonBlankString("Enter Course Name: ");
        if (course == null) {
            return;
        }
        Double credits = readPositiveDouble("Enter Credit Hours (0.5 - 20.0): ",
                Course.MIN_CREDITS, Course.MAX_CREDITS);
        if (credits == null) {
            return;
        }
        setCourseCredits(course, credits);
        out.println(String.format("Saved course '%s' = %.1f credit(s) to SQLite.", course, credits));
    }

    private void handleManageUsers() {
        requireRole(User.Role.ADMIN);
        out.println("\n--- Registered Users ---");
        for (User user : users) {
            out.println(String.format("  %-15s | %-22s | %s",
                    user.getUsername(), user.getDisplayName(), user.getRole()));
        }
        Boolean add = readYesNo("Create a new user account? (y/n): ");
        if (!Boolean.TRUE.equals(add)) {
            return;
        }
        String username = readNonBlankString("Username (min 3 chars, no spaces): ");
        if (username == null) {
            return;
        }
        String displayName = readNonBlankString("Display Name: ");
        if (displayName == null) {
            return;
        }
        String password = readNonBlankString("Password (min 4 chars): ");
        if (password == null) {
            return;
        }
        String roleInput = readNonBlankString("Role (ADMIN / TEACHER): ");
        if (roleInput == null) {
            return;
        }
        User.Role role = User.Role.valueOf(roleInput.trim().toUpperCase(Locale.ROOT));
        User created = createUser(username, displayName, password, role);
        out.println("Created user '" + created.getUsername() + "' with role " + created.getRole() + ".");
    }

    private void printCompactStudentDirectory() {
        out.println("Registered Students:");
        String fmt = "  %-6s | %s%n";
        out.printf(fmt, "ID", "Name");
        out.println("  -------+----------------------------");
        for (Student s : students) {
            out.printf(fmt, s.getId(), s.getName());
        }
    }

    private Student promptExistingStudent() {
        while (true) {
            Integer id = readPositiveInt("Enter Student ID (or 'cancel' to return): ");
            if (id == null) {
                out.println("Action cancelled.");
                return null;
            }
            Student found = findStudentByIdInternal(id);
            if (found != null) {
                return found;
            }
            out.println("No student found with ID " + id + ". Please try again.");
        }
    }

    private Integer readNewUniqueStudentId() {
        while (true) {
            Integer id = readPositiveInt("Enter Student ID (positive integer): ");
            if (id == null) {
                return null;
            }
            if (findStudentByIdInternal(id) != null) {
                out.println("Student ID " + id + " already exists. Please enter a unique ID.");
                continue;
            }
            return id;
        }
    }

    private Integer readMenuChoice(int min, int max) {
        while (true) {
            String line = readLine("Select an option (" + min + "-" + max + "): ");
            if (line == null) {
                return null;
            }
            try {
                int value = Integer.parseInt(line.trim());
                if (value >= min && value <= max) {
                    return value;
                }
                out.println("Please enter a number between " + min + " and " + max + ".");
            } catch (NumberFormatException ex) {
                out.println("Invalid input. Please enter a valid menu number.");
            }
        }
    }

    private Integer readPositiveInt(String prompt) {
        while (true) {
            String line = readLine(prompt);
            if (line == null) {
                return null;
            }
            String trimmed = line.trim();
            if (trimmed.equalsIgnoreCase(CANCEL_KEYWORD)) {
                return null;
            }
            try {
                int value = Integer.parseInt(trimmed);
                if (value > 0) {
                    return value;
                }
                out.println("ID must be a positive integer (> 0).");
            } catch (NumberFormatException ex) {
                out.println("Invalid integer. Please enter digits only.");
            }
        }
    }

    private String readNonBlankString(String prompt) {
        while (true) {
            String line = readLine(prompt);
            if (line == null) {
                return null;
            }
            String trimmed = line.trim();
            if (trimmed.equalsIgnoreCase(CANCEL_KEYWORD)) {
                return null;
            }
            if (!trimmed.isEmpty()) {
                return trimmed;
            }
            out.println("Input cannot be blank. Please try again.");
        }
    }

    private Double readValidScore(String prompt) {
        return readPositiveDouble(prompt, Student.MIN_SCORE, Student.MAX_SCORE);
    }

    private Double readPositiveDouble(String prompt, double min, double max) {
        while (true) {
            String line = readLine(prompt);
            if (line == null) {
                return null;
            }
            String trimmed = line.trim();
            if (trimmed.equalsIgnoreCase(CANCEL_KEYWORD)) {
                return null;
            }
            try {
                double value = Double.parseDouble(trimmed);
                if (!Double.isNaN(value) && !Double.isInfinite(value) && value >= min && value <= max) {
                    return value == 0.0 ? 0.0 : value;
                }
                out.println(String.format("Value must be between %.1f and %.1f.", min, max));
            } catch (NumberFormatException ex) {
                out.println(String.format("Invalid number. Enter a numeric value between %.1f and %.1f.", min, max));
            }
        }
    }

    private Boolean readYesNo(String prompt) {
        while (true) {
            String line = readLine(prompt);
            if (line == null) {
                return null;
            }
            String trimmed = line.trim().toLowerCase(Locale.ROOT);
            if (trimmed.equals("y") || trimmed.equals("yes")) {
                return Boolean.TRUE;
            }
            if (trimmed.equals("n") || trimmed.equals("no")) {
                return Boolean.FALSE;
            }
            out.println("Please answer 'y' or 'n'.");
        }
    }

    private String readLine(String prompt) {
        out.print(prompt);
        if (!scanner.hasNextLine()) {
            return null;
        }
        return scanner.nextLine();
    }

    private static String findCourseIgnoreCase(Set<String> courses, String target) {
        if (target == null) {
            return null;
        }
        for (String key : courses) {
            if (key.equalsIgnoreCase(target)) {
                return key;
            }
        }
        return null;
    }

    private String formatGradesSummary(Student student) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Double> entry : student.getGrades().entrySet()) {
            parts.add(String.format("%s=%.2f", entry.getKey(), entry.getValue()));
        }
        return String.join(", ", parts);
    }

    private int maxIdLength() {
        int max = 1;
        for (Student student : students) {
            max = Math.max(max, String.valueOf(student.getId()).length());
        }
        return max;
    }

    private int maxNameLength() {
        int max = 1;
        for (Student student : students) {
            max = Math.max(max, student.getName().length());
        }
        return max;
    }

    private static int maxCourseNameLength(List<String> courses) {
        int max = 1;
        for (String course : courses) {
            max = Math.max(max, course.length());
        }
        return max;
    }

    private static String repeat(String token, int count) {
        return token.repeat(Math.max(0, count));
    }

    private static String centerText(String text, int width) {
        if (text.length() >= width) {
            return text;
        }
        int leftPadding = (width - text.length()) / 2;
        return repeat(" ", leftPadding) + text;
    }
}
