import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SQLite persistence layer handling schema initialization, default user and dataset seeding,
 * and automatic transactional saving of students, courses, grades, and users.
 */
public class DatabaseManager {
    private final Path dbPath;
    private final String jdbcUrl;

    /**
     * Creates a DatabaseManager targeting the specified SQLite file path.
     *
     * @param dbPath SQLite database file path
     */
    public DatabaseManager(Path dbPath) {
        if (dbPath == null) {
            throw new IllegalArgumentException("Database path cannot be null.");
        }
        this.dbPath = dbPath;
        this.jdbcUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();
    }

    public Path getDbPath() {
        return dbPath;
    }

    /**
     * Opens a JDBC connection with foreign keys enabled.
     *
     * @return active SQLite Connection
     * @throws SQLException if connection fails
     */
    private Connection openConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement pragma = conn.createStatement()) {
            pragma.execute("PRAGMA foreign_keys = ON");
        }
        return conn;
    }

    /**
     * Initializes tables and seeds default users and starter CSV data if the database is new/empty.
     *
     * @param starterCsv optional starter CSV file path (may be null or absent)
     */
    public void initialize(Path starterCsv) {
        try {
            Path parent = dbPath.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to create database directory: " + ex.getMessage(), ex);
        }

        try (Connection conn = openConnection()) {
            createSchema(conn);
            seedDefaultUsersIfEmpty(conn);
            seedStarterCsvIfEmpty(conn, starterCsv);
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to initialize SQLite database: " + ex.getMessage(), ex);
        }
    }

    private void createSchema(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS users ("
                            + "username TEXT PRIMARY KEY, "
                            + "display_name TEXT NOT NULL, "
                            + "role TEXT NOT NULL CHECK(role IN ('ADMIN', 'TEACHER')), "
                            + "password_hash TEXT NOT NULL, "
                            + "salt TEXT NOT NULL)");

            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS courses ("
                            + "name TEXT PRIMARY KEY, "
                            + "credits REAL NOT NULL CHECK(credits >= 0.5 AND credits <= 20.0), "
                            + "display_order INTEGER NOT NULL DEFAULT 0)");

            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS students ("
                            + "id INTEGER PRIMARY KEY CHECK(id > 0), "
                            + "name TEXT NOT NULL)");

            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS grades ("
                            + "student_id INTEGER NOT NULL, "
                            + "course_name TEXT NOT NULL, "
                            + "score REAL NOT NULL CHECK(score >= 0.0 AND score <= 100.0), "
                            + "PRIMARY KEY (student_id, course_name), "
                            + "FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE, "
                            + "FOREIGN KEY (course_name) REFERENCES courses(name) ON UPDATE CASCADE ON DELETE CASCADE)");
        }
    }

    private void seedDefaultUsersIfEmpty(Connection conn) throws SQLException {
        if (countRows(conn, "users") > 0) {
            return;
        }
        User admin = AuthService.createUser("admin", "System Administrator", "admin123", User.Role.ADMIN);
        User teacher = AuthService.createUser("teacher", "Course Instructor", "teacher123", User.Role.TEACHER);
        insertUserInternal(conn, admin);
        insertUserInternal(conn, teacher);
    }

    private void seedStarterCsvIfEmpty(Connection conn, Path starterCsv) throws SQLException {
        if (starterCsv == null || !Files.exists(starterCsv)) {
            return;
        }
        if (countRows(conn, "students") > 0) {
            return;
        }

        try {
            CsvService.CsvImportData data = CsvService.parseStudentCsv(starterCsv, id -> false);
            if (data.students.isEmpty()) {
                return;
            }

            Map<String, Double> starterCredits = new LinkedHashMap<>();
            starterCredits.put("Math", 4.0);
            starterCredits.put("Science", 4.0);
            starterCredits.put("English", 3.0);
            starterCredits.put("Computer", 4.0);
            starterCredits.putAll(data.courseCredits);

            importBatchInternal(conn, data.students, starterCredits);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to seed starter CSV '" + starterCsv + "': " + ex.getMessage(), ex);
        }
    }

    private static int countRows(Connection conn, String tableName) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + tableName)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /**
     * Loads all registered users ordered by role then username.
     *
     * @return list of users
     */
    public List<User> loadAllUsers() {
        List<User> users = new ArrayList<>();
        String sql = "SELECT username, display_name, role, password_hash, salt FROM users "
                + "ORDER BY CASE role WHEN 'ADMIN' THEN 0 ELSE 1 END, LOWER(username)";
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                users.add(new User(
                        rs.getString("username"),
                        rs.getString("display_name"),
                        User.Role.valueOf(rs.getString("role")),
                        rs.getString("password_hash"),
                        rs.getString("salt")));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Error loading users from SQLite: " + ex.getMessage(), ex);
        }
        return users;
    }

    /**
     * Loads all courses and their credit weights in configured display order.
     *
     * @return ordered map of course name to credit hours
     */
    public LinkedHashMap<String, Double> loadAllCourses() {
        LinkedHashMap<String, Double> courses = new LinkedHashMap<>();
        String sql = "SELECT name, credits FROM courses ORDER BY display_order ASC, name ASC";
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                courses.put(rs.getString("name"), rs.getDouble("credits"));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Error loading courses from SQLite: " + ex.getMessage(), ex);
        }
        return courses;
    }

    /**
     * Loads all students and their course scores ordered by student ID and course display order.
     *
     * @return list of hydrated Student instances
     */
    public ArrayList<Student> loadAllStudents() {
        ArrayList<Student> result = new ArrayList<>();
        Map<Integer, Map<String, Double>> gradeMapByStudent = new LinkedHashMap<>();

        String gradeSql = "SELECT g.student_id, g.course_name, g.score "
                + "FROM grades g "
                + "LEFT JOIN courses c ON g.course_name = c.name "
                + "ORDER BY g.student_id ASC, COALESCE(c.display_order, 9999) ASC, g.course_name ASC";

        String studentSql = "SELECT id, name FROM students ORDER BY id ASC";

        try (Connection conn = openConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(gradeSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int studentId = rs.getInt("student_id");
                    String course = rs.getString("course_name");
                    double score = rs.getDouble("score");
                    gradeMapByStudent
                            .computeIfAbsent(studentId, k -> new LinkedHashMap<>())
                            .put(course, score);
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(studentSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt("id");
                    String name = rs.getString("name");
                    Map<String, Double> grades = gradeMapByStudent.getOrDefault(id, new LinkedHashMap<>());
                    result.add(new Student(id, name, grades));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Error loading students from SQLite: " + ex.getMessage(), ex);
        }
        return result;
    }

    /**
     * Persists a new student and any initial grades transactionally.
     *
     * @param student validated student record
     */
    public void insertStudent(Student student) {
        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);
            try {
                insertStudentRow(conn, student);
                for (Map.Entry<String, Double> entry : student.getGrades().entrySet()) {
                    String canonicalCourse = ensureCourseExists(conn, entry.getKey(), Course.DEFAULT_CREDITS);
                    upsertGradeRow(conn, student.getId(), canonicalCourse, entry.getValue());
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to save student to SQLite: " + ex.getMessage(), ex);
        }
    }

    /**
     * Deletes a student (and cascades to their grades).
     *
     * @param studentId student ID to remove
     * @return true if a row was deleted
     */
    public boolean deleteStudent(int studentId) {
        String sql = "DELETE FROM students WHERE id = ?";
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to delete student from SQLite: " + ex.getMessage(), ex);
        }
    }

    /**
     * Persists or updates a course and its credit hours.
     *
     * @param courseName canonical course name
     * @param credits    credit hours
     */
    public void upsertCourse(String courseName, double credits) {
        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);
            try {
                upsertCourseRow(conn, courseName, credits);
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to save course to SQLite: " + ex.getMessage(), ex);
        }
    }

    /**
     * Persists or updates a single course grade for a student, auto-creating the course if new.
     *
     * @param studentId  student ID
     * @param courseName course name
     * @param score      validated score in [0, 100]
     */
    public void upsertGrade(int studentId, String courseName, double score) {
        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);
            try {
                String canonicalCourse = ensureCourseExists(conn, courseName, Course.DEFAULT_CREDITS);
                upsertGradeRow(conn, studentId, canonicalCourse, score);
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to save grade to SQLite: " + ex.getMessage(), ex);
        }
    }

    /**
     * Saves a batch of imported students and course credit definitions in a single transaction.
     *
     * @param students      students to insert
     * @param courseCredits course credits to upsert
     */
    public void importBatch(List<Student> students, Map<String, Double> courseCredits) {
        try (Connection conn = openConnection()) {
            importBatchInternal(conn, students, courseCredits);
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to import batch to SQLite: " + ex.getMessage(), ex);
        }
    }

    /**
     * Persists a newly registered user account.
     *
     * @param user validated user object
     */
    public void insertUser(User user) {
        try (Connection conn = openConnection()) {
            insertUserInternal(conn, user);
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to save user to SQLite: " + ex.getMessage(), ex);
        }
    }

    private void importBatchInternal(
            Connection conn,
            List<Student> students,
            Map<String, Double> courseCredits) throws SQLException {

        conn.setAutoCommit(false);
        try {
            if (courseCredits != null) {
                for (Map.Entry<String, Double> entry : courseCredits.entrySet()) {
                    upsertCourseRow(conn, entry.getKey(), entry.getValue());
                }
            }
            for (Student student : students) {
                insertStudentRow(conn, student);
                for (Map.Entry<String, Double> entry : student.getGrades().entrySet()) {
                    String canonicalCourse = ensureCourseExists(conn, entry.getKey(), Course.DEFAULT_CREDITS);
                    upsertGradeRow(conn, student.getId(), canonicalCourse, entry.getValue());
                }
            }
            conn.commit();
        } catch (SQLException ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private static void insertUserInternal(Connection conn, User user) throws SQLException {
        String sql = "INSERT INTO users (username, display_name, role, password_hash, salt) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, user.getUsername());
            ps.setString(2, user.getDisplayName());
            ps.setString(3, user.getRole().name());
            ps.setString(4, user.getPasswordHash());
            ps.setString(5, user.getSalt());
            ps.executeUpdate();
        }
    }

    private static void insertStudentRow(Connection conn, Student student) throws SQLException {
        String sql = "INSERT INTO students (id, name) VALUES (?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, student.getId());
            ps.setString(2, student.getName());
            ps.executeUpdate();
        }
    }

    private static String ensureCourseExists(Connection conn, String courseName, double defaultCredits)
            throws SQLException {
        String checkSql = "SELECT name FROM courses WHERE LOWER(name) = LOWER(?)";
        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            ps.setString(1, courseName);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("name");
                }
            }
        }
        int nextOrder = nextCourseOrder(conn);
        String insertSql = "INSERT INTO courses (name, credits, display_order) VALUES (?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
            ps.setString(1, courseName);
            ps.setDouble(2, defaultCredits);
            ps.setInt(3, nextOrder);
            ps.executeUpdate();
        }
        return courseName;
    }

    private static void upsertCourseRow(Connection conn, String courseName, double credits) throws SQLException {
        String findSql = "SELECT name FROM courses WHERE LOWER(name) = LOWER(?)";
        String existingName = null;
        try (PreparedStatement ps = conn.prepareStatement(findSql)) {
            ps.setString(1, courseName);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    existingName = rs.getString("name");
                }
            }
        }

        if (existingName != null) {
            String updateSql = "UPDATE courses SET credits = ? WHERE name = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setDouble(1, credits);
                ps.setString(2, existingName);
                ps.executeUpdate();
            }
        } else {
            int nextOrder = nextCourseOrder(conn);
            String insertSql = "INSERT INTO courses (name, credits, display_order) VALUES (?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                ps.setString(1, courseName);
                ps.setDouble(2, credits);
                ps.setInt(3, nextOrder);
                ps.executeUpdate();
            }
        }
    }

    private static int nextCourseOrder(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COALESCE(MAX(display_order), 0) + 1 FROM courses")) {
            return rs.next() ? rs.getInt(1) : 1;
        }
    }

    private static void upsertGradeRow(Connection conn, int studentId, String courseName, double score)
            throws SQLException {
        String sql = "INSERT INTO grades (student_id, course_name, score) VALUES (?, ?, ?) "
                + "ON CONFLICT(student_id, course_name) DO UPDATE SET score = excluded.score";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            ps.setString(2, courseName);
            ps.setDouble(3, score);
            ps.executeUpdate();
        }
    }
}
