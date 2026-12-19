# Academic Grade Management System

An object-oriented Java application (JDK 17+) featuring **SQLite auto-save persistence**, **role-based login (`ADMIN` / `TEACHER`)**, a **course credit weighted GPA system**, **RFC-4180 CSV import & report export**, **advanced cohort analytics**, a **Java Swing desktop GUI** with a **CLI fallback**, and a **JUnit 5 test suite**.

## Project Structure

- `Student.java` — Encapsulated student model (`id`, `name`, `grades` map) with getter/setter validation, unmodifiable defensive copies, case-insensitive course matching, unweighted and credit-weighted GPA (`getWeightedGpa`), letter grades, and academic standing tiers.
- `Course.java` — Validated course entity storing course name and credit hours (`0.5`–`20.0`, default `3.0`).
- `User.java` & `AuthService.java` — User model (`ADMIN`, `TEACHER`) with random 16-byte salt + SHA-256 password hashing and constant-time credential verification.
- `DatabaseManager.java` — SQLite JDBC persistence layer (`grade_manager.db`) managing `users`, `courses`, `students`, and `grades` tables with foreign keys, default seeding, and automatic transactional saving.
- `CsvService.java` — RFC-4180 CSV parser (quoted fields, embedded commas, escaped quotes `""`, BOM stripping, optional credit header annotations like `math_score(4)` / `English [3cr]`) and CSV report card exporter.
- `AnalyticsService.java` — Computes cohort & per-course mean, median, population standard deviation, min/max, pass rates (`>= 60%`), letter grade distribution, and weighted GPA rankings.
- `GradeManager.java` — Core cohort manager (`ArrayList<Student>`) enforcing RBAC permissions, automatic SQLite persistence, formatted `String.format()` report cards, and `--cli` console mode.
- `GradeManagerGUI.java` — Java Swing desktop interface with login dialog, searchable/sortable student grades table, course credit manager, custom `Graphics2D` grade distribution bar chart, report card preview & CSV export, and Admin user management.
- `test/` — JUnit 5 automated tests: `StudentTest.java`, `CsvServiceTest.java`, and `GradeManagerSystemTest.java`.
- `lib/` — Bundled dependencies (`sqlite-jdbc-3.47.1.0.jar`, `slf4j-api-2.0.16.jar`, `slf4j-nop-2.0.16.jar`, `junit-platform-console-standalone-1.11.4.jar`).
- `sample_student_grades.csv` — Starter dataset (auto-seeded into SQLite on first launch if the database has no students).
- `docs/` — Application screenshots embedded below.
- `run-gui.bat`, `run-cli.bat`, `run-tests.bat` — Windows one-click scripts to launch the GUI, CLI, or JUnit 5 test runner.

## Prerequisites

- **Java Development Kit (JDK 17+)**

## Quick Start

> **PowerShell tip:** First `cd` into the project folder and prefix `.bat` scripts with `.\` (for example, `.\run-gui.bat`, `.\run-cli.bat`, `.\run-tests.bat`). In Command Prompt (`cmd`), omit `.\`.

### Launch Swing Desktop GUI (Default)

Double-click `run-gui.bat`, or run from the project directory:

```bat
run-gui.bat        # Command Prompt
.\run-gui.bat      # PowerShell
```

Or manually:

```bat
javac -cp ".;lib/*" -d out *.java
java -cp "out;lib/*" GradeManager
```

### Launch Console (CLI) Mode

```bat
run-cli.bat        # Command Prompt
.\run-cli.bat      # PowerShell
```

Or manually:

```bat
java -cp "out;lib/*" GradeManager --cli
```

*(Optional flags: `--db=custom.db` to target a different SQLite file, or pass a `.csv` path as an argument to seed an empty database from a custom starter CSV.)*

### Run JUnit 5 Automated Tests

```bat
run-tests.bat      # Command Prompt
.\run-tests.bat    # PowerShell
```

Or manually:

```bat
javac -cp "out;lib/*" -d out-test test\*.java
java -jar lib\junit-platform-console-standalone-1.11.4.jar execute --class-path "out;out-test;lib\sqlite-jdbc-3.47.1.0.jar;lib\slf4j-api-2.0.16.jar;lib\slf4j-nop-2.0.16.jar" --scan-class-path out-test
```

## Demo Accounts & Role Permissions

On first run, `DatabaseManager` seeds two demo accounts into SQLite:

| Role      | Username  | Password     | Permissions |
| --------- | --------- | ------------ | ----------- |
| `ADMIN`   | `admin`   | `admin123`   | Full access: add/delete students, record marks, configure course credits, import/export CSV, view analytics & report cards, create user accounts |
| `TEACHER` | `teacher` | `teacher123` | Instructional access: view students, record/update marks, view analytics & report cards, export report CSV (restricted from student deletion, credit changes, bulk CSV import, and user management) |

All permission checks are enforced in `GradeManager` (`SecurityException`) as well as in the Swing GUI and console menu.

## Weighted GPA & Course Credit System

Course credits are stored in SQLite (`courses` table) and default on starter dataset seeding to:

- `Math`: **4.0 credits**
- `Science`: **4.0 credits**
- `English`: **3.0 credits**
- `Computer`: **4.0 credits**
- Any newly added course defaults to **3.0 credits** unless updated by an Admin (`0.5`–`20.0`).

Weighted GPA is computed as:

$$\text{Weighted GPA} = \frac{\sum (\text{Course Grade Point} \times \text{Course Credits})}{\sum \text{Course Credits}}$$

| Score Range     | Letter Grade | Grade Points |
| --------------- | ------------ | ------------ |
| `>= 93.0`       | A            | 4.0          |
| `90.0 – < 93.0` | A-           | 3.7          |
| `87.0 – < 90.0` | B+           | 3.3          |
| `83.0 – < 87.0` | B            | 3.0          |
| `80.0 – < 83.0` | B-           | 2.7          |
| `77.0 – < 80.0` | C+           | 2.3          |
| `73.0 – < 77.0` | C            | 2.0          |
| `70.0 – < 73.0` | C-           | 1.7          |
| `67.0 – < 70.0` | D+           | 1.3          |
| `60.0 – < 67.0` | D            | 1.0          |
| `< 60.0`        | F            | 0.0          |

**Academic Standing Tiers:** `Dean's Honors` (`>= 3.70`), `High Merit` (`>= 3.30`), `Good Standing` (`>= 2.00`), `Probation` (`< 2.00`).

## Architecture & Verification Summary

1. **Automatic SQLite Persistence (`DatabaseManager.java`)**: Every add/delete student, mark entry, course credit edit, user creation, and CSV import immediately commits transactionally to `grade_manager.db` with `PRAGMA foreign_keys = ON`.
2. **Improved CSV Parsing & Export (`CsvService.java`)**: Full RFC-4180 parser handling quoted commas, escaped quotes (`""`), multi-line quotes, UTF-8 BOM, duplicate course columns, and row-by-row validation warnings; `exportReportCards` writes ranked cohort reports with weighted and unweighted GPAs.
3. **Encapsulation & Input Validation (`Student.java`, `GradeManager.java`)**: Positive unique student IDs (`> 0`), non-blank trimmed names, finite scores in `[0.0, 100.0]`, unmodifiable defensive copies (`getGrades()`, `getStudents()`), and atomic `setGrades(...)`.
4. **Analytics & Statistics (`AnalyticsService.java`)**: Exact mean, non-mutating odd/even median, population standard deviation, min/max, pass rate (`>= 60%`), letter-grade distribution, and competition ranking while excluding ungraded students from averages.
5. **Automated JUnit 5 Verification (`test/`)**: 11 tests covering validation, weighted GPA, RFC-4180 CSV import/export, SQLite restart persistence, RBAC enforcement, analytics math, and scripted CLI workflow.

## Screenshots

### Role-Based Login Dialog
![Role-Based Login Dialog](docs/login-screen.png)

### Students & Grades Dashboard
![Students & Grades Dashboard](docs/students-dashboard.png)

### Individual Academic Report Card
![Individual Academic Report Card](docs/individual-report-card.png)
