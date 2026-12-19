import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Console-based Text Analysis Tool that computes word counts, unique word counts,
 * average sentence length, and the top 10 most frequent words from a text file.
 */
public class WordAnalyzer {

    private static final String DEFAULT_INPUT_FILE = "sample_article.txt";
    private static final int TOP_WORD_LIMIT = 10;
    private static final String UTF8_BOM = "\uFEFF";

    // Match sentence-ending punctuation (. ! ?) followed by whitespace, end-of-text,
    // or a closing quote/bracket so decimals (e.g., 3.14) and domains are preserved.
    private static final Pattern SENTENCE_BOUNDARY_PATTERN =
            Pattern.compile("[.!?]+(?=\\s|$|[\"'\\)\\]\\u201D\\u2019])");

    // Strip straight and curly apostrophes inside or adjacent to words, then turn
    // any remaining non-letter/non-digit characters into whitespace delimiters.
    private static final Pattern APOSTROPHE_PATTERN = Pattern.compile("['\\u2019]");
    private static final Pattern NON_WORD_CHAR_PATTERN = Pattern.compile("[^\\p{L}\\p{N}\\s]+");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");

    private record AnalysisReport(
            int totalWords,
            int uniqueWords,
            int sentenceCount,
            double averageSentenceLength,
            List<Map.Entry<String, Integer>> sortedFrequencies
    ) {
    }

    public static void main(String[] args) {
        if (args.length > 1) {
            System.err.println("Error: Too many arguments.");
            printUsage();
            System.exit(1);
        }

        if (args.length == 1 && ("--help".equals(args[0]) || "-h".equals(args[0]))) {
            printUsage();
            return;
        }

        String requestedPath = args.length == 1 ? args[0] : DEFAULT_INPUT_FILE;
        Path inputPath = validateAndResolvePath(requestedPath);
        if (inputPath == null) {
            System.exit(1);
        }

        String rawText;
        try {
            rawText = readFileContent(inputPath);
        } catch (IOException e) {
            System.err.println("Error: Unable to read file '" + inputPath + "': " + e.getMessage());
            System.exit(1);
            return;
        }

        AnalysisReport report = analyzeText(rawText);
        printReport(requestedPath, report);
    }

    private static void printUsage() {
        System.out.println("Usage: java WordAnalyzer [file_path]");
        System.out.println("Defaults to '" + DEFAULT_INPUT_FILE + "' when no file path is specified.");
    }

    private static Path validateAndResolvePath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            System.err.println("Error: Input file path cannot be empty or blank.");
            return null;
        }

        Path path;
        try {
            path = Path.of(rawPath.trim());
        } catch (InvalidPathException e) {
            System.err.println("Error: Invalid file path '" + rawPath + "': " + e.getReason());
            return null;
        }

        if (!Files.exists(path)) {
            System.err.println("Error: File not found: '" + path + "'.");
            return null;
        }

        if (Files.isDirectory(path)) {
            System.err.println("Error: Path is a directory, not a file: '" + path + "'.");
            return null;
        }

        if (!Files.isReadable(path)) {
            System.err.println("Error: File is not readable: '" + path + "'.");
            return null;
        }

        return path;
    }

    private static String readFileContent(Path path) throws IOException {
        try {
            return readWithCharset(path, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            // Fall back to Windows-1252 if the text file contains legacy ANSI characters.
            return readWithCharset(path, Charset.forName("windows-1252"));
        }
    }

    private static String readWithCharset(Path path, Charset charset) throws IOException {
        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = Files.newBufferedReader(path, charset)) {
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                if (firstLine) {
                    if (line.startsWith(UTF8_BOM)) {
                        line = line.substring(1);
                    }
                    firstLine = false;
                } else {
                    content.append('\n');
                }
                content.append(line);
            }
        }
        return content.toString();
    }

    private static AnalysisReport analyzeText(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return new AnalysisReport(0, 0, 0, 0.0, List.of());
        }

        String lowercasedText = rawText.toLowerCase(Locale.ROOT);
        // Split sentences before removing punctuation so sentence boundaries stay intact.
        String[] sentenceSegments = SENTENCE_BOUNDARY_PATTERN.split(lowercasedText);

        HashMap<String, Integer> wordFrequencies = new HashMap<>();
        int totalWords = 0;
        int sentenceCount = 0;

        for (String segment : sentenceSegments) {
            List<String> words = extractWordTokens(segment);
            if (words.isEmpty()) {
                continue;
            }
            sentenceCount++;
            totalWords += words.size();
            for (String word : words) {
                wordFrequencies.merge(word, 1, Integer::sum);
            }
        }

        double averageSentenceLength = sentenceCount == 0
                ? 0.0
                : (double) totalWords / sentenceCount;

        List<Map.Entry<String, Integer>> sortedEntries = sortFrequenciesDescending(wordFrequencies);

        return new AnalysisReport(
                totalWords,
                wordFrequencies.size(),
                sentenceCount,
                averageSentenceLength,
                sortedEntries
        );
    }

    private static List<String> extractWordTokens(String text) {
        String withoutApostrophes = APOSTROPHE_PATTERN.matcher(text).replaceAll("");
        String withoutPunctuation = NON_WORD_CHAR_PATTERN.matcher(withoutApostrophes).replaceAll(" ").trim();
        if (withoutPunctuation.isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.asList(WHITESPACE_PATTERN.split(withoutPunctuation));
    }

    private static List<Map.Entry<String, Integer>> sortFrequenciesDescending(Map<String, Integer> frequencies) {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(frequencies.entrySet());
        entries.sort(
                Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey())
        );
        return Collections.unmodifiableList(entries);
    }

    private static void printReport(String inputLabel, AnalysisReport report) {
        System.out.println("==================================================");
        System.out.println("               TEXT ANALYSIS REPORT               ");
        System.out.println("==================================================");
        System.out.printf(Locale.ROOT, "Input File              : %s%n", inputLabel);
        System.out.printf(Locale.ROOT, "Total Words             : %d%n", report.totalWords());
        System.out.printf(Locale.ROOT, "Unique Words            : %d%n", report.uniqueWords());
        System.out.printf(Locale.ROOT, "Total Sentences         : %d%n", report.sentenceCount());
        System.out.printf(Locale.ROOT, "Average Sentence Length : %.2f words%n", report.averageSentenceLength());

        if (report.totalWords() == 0 || report.sortedFrequencies().isEmpty()) {
            System.out.println();
            System.out.println("Notice: The input file is empty or contains no valid word tokens.");
            return;
        }

        int displayCount = Math.min(TOP_WORD_LIMIT, report.sortedFrequencies().size());
        List<Map.Entry<String, Integer>> topEntries = report.sortedFrequencies().subList(0, displayCount);

        int wordColWidth = "Word".length();
        int freqColWidth = "Frequency".length();
        for (Map.Entry<String, Integer> entry : topEntries) {
            wordColWidth = Math.max(wordColWidth, entry.getKey().length());
            freqColWidth = Math.max(freqColWidth, String.valueOf(entry.getValue()).length());
        }

        String border = "+------+"
                + "-".repeat(wordColWidth + 2) + "+"
                + "-".repeat(freqColWidth + 2) + "+"
                + "--------+";
        String rowFormat = "| %4s | %-" + wordColWidth + "s | %" + freqColWidth + "s | %6s |%n";

        System.out.println();
        System.out.printf(Locale.ROOT, "Top %d Most Frequent Words:%n", displayCount);
        System.out.println(border);
        System.out.printf(Locale.ROOT, rowFormat, "Rank", "Word", "Frequency", "Share");
        System.out.println(border);

        for (int i = 0; i < displayCount; i++) {
            Map.Entry<String, Integer> entry = topEntries.get(i);
            double percentage = (entry.getValue() * 100.0) / report.totalWords();
            String shareText = String.format(Locale.ROOT, "%.2f%%", percentage);
            System.out.printf(
                    Locale.ROOT,
                    rowFormat,
                    i + 1,
                    entry.getKey(),
                    entry.getValue(),
                    shareText
            );
        }
        System.out.println(border);
    }
}
