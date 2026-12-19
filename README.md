# Datheon Java Internship

A collection of Java 17+ applications built for the Datheon Java Internship.

## Prerequisites

- **Java Development Kit (JDK) 17 or higher** (`javac` and `java` on `PATH`)

## Projects Overview

| Folder | Project | Entry Point | Details |
|---|---|---|---|
| [TASK-1](./TASK-1) | Academic Grade Management System | `GradeManager` | [TASK-1 README](./TASK-1/README.md) |
| [TASK-2](./TASK-2) | Core Banking Engine & Interactive ATM | `ATM` | [TASK-2 README](./TASK-2/README.md) |
| [TASK-3](./TASK-3) | Text Analysis Tool | `WordAnalyzer` | [TASK-3 README](./TASK-3/README.md) |

---

## 1. [TASK-1](./TASK-1) — Academic Grade Management System

An object-oriented grade management system featuring SQLite persistence, role-based login (`ADMIN` / `TEACHER`), credit-weighted GPA computation, RFC-4180 CSV import/export, cohort analytics, a Java Swing GUI with CLI mode, and JUnit 5 tests.

**Run from `TASK-1`:**

```powershell
cd TASK-1
.\run-gui.bat      # Launch Swing GUI
.\run-cli.bat      # Launch Console CLI
.\run-tests.bat    # Run JUnit 5 tests (11 tests)
```

---

## 2. [TASK-2](./TASK-2) — Core Banking Engine & Interactive ATM

An object-oriented banking engine and interactive console ATM with `SavingsAccount` and `CheckingAccount` polymorphism, `BigDecimal` financial arithmetic, salted SHA-256 PIN authentication with 3-strike lockout, custom checked exceptions, and immutable `TransactionLog` audit trails.

**Compile & run from `TASK-2`:**

```powershell
cd TASK-2
javac -Xlint:all -Werror *.java
java ATM
```

**Run unit/integration tests:**

```powershell
java BankingEngineTest
```

---

## 3. [TASK-3](./TASK-3) — Text Analysis Tool

A lightweight console text analyzer using `BufferedReader`, regular expressions, and `HashMap<String, Integer>` to compute total words, unique words, sentence count, average sentence length, and a sorted top-10 word frequency table.

**Compile & run from `TASK-3`:**

```powershell
cd TASK-3
javac -Xlint:all -Werror WordAnalyzer.java
java WordAnalyzer sample_article.txt
```
