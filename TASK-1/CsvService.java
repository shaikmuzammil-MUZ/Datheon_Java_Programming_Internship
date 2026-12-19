import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RFC-4180 compliant CSV parser and exporter with header validation,
 * quoted-field support, BOM stripping, and detailed row error reporting.
 */
public final class CsvService {
    private static final Pattern CREDIT_SUFFIX_PATTERN = Pattern.compile(
            "^(.*?)(?:\\((\\d+(?:\\.\\d+)?)\\)|\\[(\\d+(?:\\.\\d+)?)cr\\])\\s*$",
            Pattern.CASE_INSENSITIVE);

    private CsvService() {
    }

    /**
     * Imports student records and optional course credit annotations from a CSV file.
     *
     * @param csvPath          source CSV path
     * @param existingIdCheck  predicate returning true if a student ID already exists in cohort
     * @return parsed students, discovered course credits, skip count, and warnings
     * @throws IOException if file I/O fails
     */
    public static CsvImportData parseStudentCsv(Path csvPath, IntPredicate existingIdCheck) throws IOException {
        List<Student> parsedStudents = new ArrayList<>();
        Map<String, Double> discoveredCredits = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        Set<Integer> batchSeenIds = new LinkedHashSet<>();
        int skipped = 0;

        try (BufferedReader reader = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            List<LogicalRecord> records = readLogicalRecords(reader);
            if (records.isEmpty()) {
                warnings.add("CSV file is empty.");
                return new CsvImportData(parsedStudents, discoveredCredits, 0, warnings);
            }

            LogicalRecord headerRecord = records.get(0);
            String[] headers = parseCsvRow(stripBom(headerRecord.rawText));
            if (headers.length < 2) {
                throw new IllegalArgumentException(
                        "Invalid CSV header on line " + headerRecord.startLine
                                + ": expected at least student_id and name columns.");
            }

            List<String> courseNames = new ArrayList<>();
            Set<String> seenHeadersLower = new LinkedHashSet<>();
            for (int i = 2; i < headers.length; i++) {
                CourseHeader parsedHeader = parseCourseHeader(headers[i]);
                if (parsedHeader.name.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Invalid CSV header on line " + headerRecord.startLine
                                    + ": blank course column at index " + (i + 1) + ".");
                }
                String lower = parsedHeader.name.toLowerCase(Locale.ROOT);
                if (!seenHeadersLower.add(lower)) {
                    throw new IllegalArgumentException(
                            "Duplicate course column '" + parsedHeader.name + "' in CSV header.");
                }
                courseNames.add(parsedHeader.name);
                if (parsedHeader.credits != null) {
                    new Course(parsedHeader.name, parsedHeader.credits);
                    discoveredCredits.put(parsedHeader.name, parsedHeader.credits);
                }
            }

            for (int idx = 1; idx < records.size(); idx++) {
                LogicalRecord record = records.get(idx);
                try {
                    String[] fields = parseCsvRow(record.rawText);
                    if (fields.length < 2) {
                        throw new IllegalArgumentException("Missing student_id or name column.");
                    }
                    if (fields.length > headers.length) {
                        throw new IllegalArgumentException(
                                "Too many columns (" + fields.length + " vs " + headers.length + " header columns).");
                    }

                    int id = Integer.parseInt(fields[0]);
                    if (id <= 0) {
                        throw new IllegalArgumentException("Student ID must be a positive integer.");
                    }
                    if ((existingIdCheck != null && existingIdCheck.test(id)) || batchSeenIds.contains(id)) {
                        throw new IllegalArgumentException("Duplicate student ID " + id + ".");
                    }

                    String name = fields[1];
                    Map<String, Double> grades = new LinkedHashMap<>();
                    for (int col = 2; col < headers.length && col < fields.length; col++) {
                        String rawCell = fields[col];
                        if (rawCell.isEmpty()) {
                            continue;
                        }
                        double score = Double.parseDouble(rawCell);
                        grades.put(courseNames.get(col - 2), score);
                    }

                    Student student = new Student(id, name, grades);
                    batchSeenIds.add(id);
                    parsedStudents.add(student);
                } catch (IllegalArgumentException ex) {
                    skipped++;
                    warnings.add("Line " + record.startLine + ": " + ex.getMessage());
                }
            }
        }

        return new CsvImportData(parsedStudents, discoveredCredits, skipped, warnings);
    }

    /**
     * Exports the full cohort academic grade sheet with weighted GPA, rankings,
     * and academic standing to an RFC-4180 CSV file.
     *
     * @param outputPath    target CSV path
     * @param students      cohort students
     * @param courses       ordered list of course names
     * @param courseCredits course credits map
     * @param analytics     precomputed cohort analytics (for rankings and standings)
     * @throws IOException if file write fails
     */
    public static void exportReportCards(
            Path outputPath,
            List<Student> students,
            List<String> courses,
            Map<String, Double> courseCredits,
            AnalyticsService.CohortAnalytics analytics) throws IOException {

        Path parent = outputPath.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            List<String> headerCols = new ArrayList<>();
            headerCols.add("Rank");
            headerCols.add("Student ID");
            headerCols.add("Student Name");
            for (String course : courses) {
                double credits = Student.resolveCourseCredits(course, courseCredits);
                headerCols.add(String.format(Locale.ROOT, "%s (%.1f cr)", course, credits));
            }
            headerCols.add("Total Credits");
            headerCols.add("Average (%)");
            headerCols.add("Weighted GPA");
            headerCols.add("Unweighted GPA");
            headerCols.add("Letter Grade");
            headerCols.add("Academic Standing");
            writer.write(formatCsvRow(headerCols));
            writer.newLine();

            for (Student student : students) {
                List<String> rowCols = new ArrayList<>();
                AnalyticsService.StudentStanding standing = analytics.findStandingByStudentId(student.getId());
                rowCols.add(standing != null ? String.valueOf(standing.rank) : "-");
                rowCols.add(String.valueOf(student.getId()));
                rowCols.add(student.getName());

                for (String course : courses) {
                    Double score = student.getGrade(course);
                    rowCols.add(score != null ? String.format(Locale.ROOT, "%.2f", score) : "");
                }

                if (student.hasGrades()) {
                    double weightedGpa = student.getWeightedGpa(courseCredits);
                    rowCols.add(String.format(Locale.ROOT, "%.1f", student.getTotalCredits(courseCredits)));
                    rowCols.add(String.format(Locale.ROOT, "%.2f", student.getAverageScore()));
                    rowCols.add(String.format(Locale.ROOT, "%.2f", weightedGpa));
                    rowCols.add(String.format(Locale.ROOT, "%.2f", student.getCumulativeGpa()));
                    rowCols.add(student.getLetterGrade());
                    rowCols.add(Student.gpaToAcademicStanding(weightedGpa));
                } else {
                    rowCols.add("0.0");
                    rowCols.add("");
                    rowCols.add("");
                    rowCols.add("");
                    rowCols.add("N/A");
                    rowCols.add("No Grades");
                }
                writer.write(formatCsvRow(rowCols));
                writer.newLine();
            }
        }
    }

    /**
     * Parses a single logical RFC-4180 CSV record into trimmed field strings.
     * Supports quoted fields with commas and escaped double quotes ("").
     *
     * @param record raw CSV record string
     * @return array of trimmed field values
     */
    public static String[] parseCsvRow(String record) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean fieldStartedQuoted = false;
        boolean closedQuote = false;

        for (int i = 0; i < record.length(); i++) {
            char ch = record.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < record.length() && record.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                        closedQuote = true;
                    }
                } else {
                    current.append(ch);
                }
            } else {
                if (ch == ',') {
                    fields.add(current.toString().trim());
                    current.setLength(0);
                    fieldStartedQuoted = false;
                    closedQuote = false;
                } else if (ch == '"') {
                    if (!fieldStartedQuoted && current.toString().trim().isEmpty()) {
                        current.setLength(0);
                        inQuotes = true;
                        fieldStartedQuoted = true;
                    } else {
                        throw new IllegalArgumentException("Unexpected quote inside unquoted CSV field.");
                    }
                } else if (closedQuote) {
                    if (!Character.isWhitespace(ch)) {
                        throw new IllegalArgumentException("Unexpected trailing characters after closing quote.");
                    }
                } else {
                    current.append(ch);
                }
            }
        }

        if (inQuotes) {
            throw new IllegalArgumentException("Unclosed quoted field in CSV record.");
        }
        fields.add(current.toString().trim());
        return fields.toArray(new String[0]);
    }

    /**
     * Formats values as a properly escaped RFC-4180 CSV line.
     *
     * @param values field values
     * @return CSV line without trailing newline
     */
    public static String formatCsvRow(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsvField(values.get(i)));
        }
        return sb.toString();
    }

    private static String escapeCsvField(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"")
                || value.contains("\n") || value.contains("\r");
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static List<LogicalRecord> readLogicalRecords(BufferedReader reader) throws IOException {
        List<LogicalRecord> records = new ArrayList<>();
        StringBuilder buffer = new StringBuilder();
        int startLine = -1;
        int lineNumber = 0;
        String line;

        while ((line = reader.readLine()) != null) {
            lineNumber++;
            if (buffer.length() == 0) {
                if (line.trim().isEmpty()) {
                    continue;
                }
                startLine = lineNumber;
                buffer.append(line);
            } else {
                buffer.append('\n').append(line);
            }

            if (hasBalancedQuotes(buffer)) {
                records.add(new LogicalRecord(startLine, buffer.toString()));
                buffer.setLength(0);
                startLine = -1;
            }
        }

        if (buffer.length() > 0) {
            records.add(new LogicalRecord(startLine, buffer.toString()));
        }
        return records;
    }

    private static boolean hasBalancedQuotes(CharSequence text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '"') {
                count++;
            }
        }
        return count % 2 == 0;
    }

    private static String stripBom(String text) {
        if (text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF') {
            return text.substring(1);
        }
        return text;
    }

    private static CourseHeader parseCourseHeader(String rawHeader) {
        String trimmed = rawHeader == null ? "" : rawHeader.trim();
        Double credits = null;

        Matcher matcher = CREDIT_SUFFIX_PATTERN.matcher(trimmed);
        if (matcher.matches()) {
            trimmed = matcher.group(1).trim();
            String creditToken = matcher.group(2) != null ? matcher.group(2) : matcher.group(3);
            if (creditToken != null) {
                credits = Double.parseDouble(creditToken);
            }
        }

        String formattedName = formatCourseName(trimmed);
        return new CourseHeader(formattedName, credits);
    }

    /**
     * Converts a raw CSV column header such as {@code math_score} into {@code Math}.
     *
     * @param rawHeader raw column header
     * @return formatted title-cased course name
     */
    public static String formatCourseName(String rawHeader) {
        String cleaned = rawHeader == null ? "" : rawHeader.trim();
        if (cleaned.toLowerCase(Locale.ROOT).endsWith("_score")) {
            cleaned = cleaned.substring(0, cleaned.length() - "_score".length());
        }
        cleaned = cleaned.replace('_', ' ').trim();
        if (cleaned.isEmpty()) {
            return "";
        }
        String[] words = cleaned.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            String word = words[i];
            sb.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                sb.append(word.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.toString();
    }

    private static final class LogicalRecord {
        private final int startLine;
        private final String rawText;

        private LogicalRecord(int startLine, String rawText) {
            this.startLine = startLine;
            this.rawText = rawText;
        }
    }

    private static final class CourseHeader {
        private final String name;
        private final Double credits;

        private CourseHeader(String name, Double credits) {
            this.name = name;
            this.credits = credits;
        }
    }

    /**
     * Result returned from {@link #parseStudentCsv(Path, IntPredicate)}.
     */
    public static final class CsvImportData {
        public final List<Student> students;
        public final Map<String, Double> courseCredits;
        public final int skippedCount;
        public final List<String> warnings;

        private CsvImportData(
                List<Student> students,
                Map<String, Double> courseCredits,
                int skippedCount,
                List<String> warnings) {
            this.students = Collections.unmodifiableList(students);
            this.courseCredits = Collections.unmodifiableMap(courseCredits);
            this.skippedCount = skippedCount;
            this.warnings = Collections.unmodifiableList(warnings);
        }
    }
}
