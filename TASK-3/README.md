# Text Analysis Tool (`WordAnalyzer`)

A Java 17+ console application that reads a text file and reports total word count, unique word count, sentence count, average sentence length in words, and a formatted terminal table of the top 10 most frequent words.

## Deliverables

- `WordAnalyzer.java` — Main Java 17+ console application (zero external dependencies).
- `sample_article.txt` — Input dataset analyzed by default when no file argument is supplied.
- `README.md` — Project documentation, build/run instructions, and sample output.
- `.gitignore` — Excludes compiled `.class` artifacts and OS/log files.

## Features

- Reads text files using `BufferedReader` (`Files.newBufferedReader`) with UTF-8 BOM handling and Windows-1252 fallback.
- Preserves sentence boundaries (`.`, `!`, `?`) to calculate average sentence length before stripping punctuation.
- Converts text to lowercase (`Locale.ROOT`), removes punctuation, and splits text into word tokens using regular expressions.
- Tracks word frequencies in a `HashMap<String, Integer>`.
- Sorts entries in descending order by frequency with deterministic alphabetical tie-breaking.
- Displays the top 10 most frequent words in an auto-sized terminal table.
- Accepts a custom file path via command-line argument (defaults to `sample_article.txt`).
- Handles missing files, empty files, punctuation-only files, directories, and invalid paths gracefully.

## Prerequisites

- **Java Development Kit (JDK) 17 or higher** (`javac` and `java` on `PATH`).

## How to Compile and Run

Open a terminal inside the `TASK-3` directory:

```powershell
cd "C:\Users\ASUS\OneDrive\Desktop\Shaik Mujamil\Internship\DATHEON\TASK-3"
```

### 1. Compile

```powershell
javac -Xlint:all -Werror WordAnalyzer.java
```

### 2. Run with `sample_article.txt`

```powershell
java WordAnalyzer sample_article.txt
```

Or run with the default input file (`sample_article.txt`):

```powershell
java WordAnalyzer
```

### 3. Run with Any Custom File or Test Edge Cases

```powershell
java WordAnalyzer path/to/your_file.txt
java WordAnalyzer --help
```

## Verified Output (`sample_article.txt`)

```text
==================================================
               TEXT ANALYSIS REPORT               
==================================================
Input File              : sample_article.txt
Total Words             : 46
Unique Words            : 41
Total Sentences         : 3
Average Sentence Length : 15.33 words

Top 10 Most Frequent Words:
+------+---------------+-----------+--------+
| Rank | Word          | Frequency |  Share |
+------+---------------+-----------+--------+
|    1 | and           |         3 |  6.52% |
|    2 | data          |         2 |  4.35% |
|    3 | modern        |         2 |  4.35% |
|    4 | software      |         2 |  4.35% |
|    5 | architectures |         1 |  2.17% |
|    6 | are           |         1 |  2.17% |
|    7 | artificial    |         1 |  2.17% |
|    8 | automation    |         1 |  2.17% |
|    9 | build         |         1 |  2.17% |
|   10 | clean         |         1 |  2.17% |
+------+---------------+-----------+--------+
```
