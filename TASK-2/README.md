# Core Banking Engine & Interactive ATM (`TASK-2`)

A Java (JDK 17+) object-oriented **Core Banking Engine** and **Interactive ATM Console Application** modeling customer bank accounts with polymorphic interest computation, salted SHA-256 PIN verification, brute-force lockout protection, checking overdraft limits, savings minimum balance rules, custom checked exceptions, and immutable transaction audit trails.

---

## Key Features

- **OOP Architecture**: Abstract `Account` base class implementing the `InterestBearing` interface, extended by `SavingsAccount` and `CheckingAccount` for polymorphic withdrawals, availability checks, and interest calculation.
- **Financial Precision**: All monetary values use `BigDecimal` normalized to 2 decimal places (`RoundingMode.HALF_UP`) via `MoneyUtils` to eliminate floating-point rounding drift.
- **PIN Security & Lockout**: `Customer` hashes 4–6 digit PINs with a per-customer 16-byte `SecureRandom` salt + `SHA-256` and constant-time comparison (`MessageDigest.isEqual`). Three consecutive invalid PIN attempts lock the customer profile and block further withdrawals or transfers until administratively unlocked.
- **Overdraft & Minimum Balance Protection**:
  - **Checking Accounts** allow withdrawals and transfers up to `balance + overdraftLimit`, tagging negative-balance withdrawals as `OVERDRAFT_WITHDRAWAL` and negative-balance outgoing transfers as `TRANSFER_OUT` with `[Overdraft utilized]`.
  - **Savings Accounts** prohibit overdrafts and enforce a configurable `minimumBalance`.
- **Custom Exception Integrity**: Typed checked exceptions enforce transaction boundaries so failed deposits, withdrawals, transfers, or PIN checks never leave partial state changes.
- **Immutable Audit Trail**: Every account maintains an unmodifiable `List<TransactionLog>` (Java 17 `record`) recording sequential `TXN-xxxxxx` IDs, timestamps, event types, `SUCCESS`/`FAILED` status, amounts, resulting balances, and descriptions — including declined transactions and security events.
- **Atomic Transfers**: `Bank.transfer(...)` validates both accounts, verifies PIN authorization, debits source, and credits destination atomically with rollback protection.

---

## Class Diagram

```mermaid
classDiagram
    class InterestBearing {
        <<interface>>
        +getAnnualInterestRate() BigDecimal
        +calculateInterest() BigDecimal
        +calculateInterest(int months) BigDecimal
        +applyInterest() BigDecimal
        +applyInterest(int months) BigDecimal
    }

    class Account {
        <<abstract>>
        -String accountNumber
        -Customer owner
        -BigDecimal balance
        -BigDecimal annualInterestRate
        -List~TransactionLog~ transactionLogs
        +deposit(BigDecimal amount)
        +withdraw(BigDecimal amount)
        +withdraw(BigDecimal amount, String pin)
        +getAvailableFunds()* BigDecimal
        +getAccountType()* String
    }

    class SavingsAccount {
        -BigDecimal minimumBalance
        +getMinimumBalance() BigDecimal
        +getAvailableFunds() BigDecimal
        +getAccountType() String
    }

    class CheckingAccount {
        -BigDecimal overdraftLimit
        +getOverdraftLimit() BigDecimal
        +getOverdraftUsed() BigDecimal
        +getAvailableFunds() BigDecimal
        +getAccountType() String
    }

    class Customer {
        -String customerId
        -String fullName
        -byte[] pinSalt
        -byte[] pinHash
        -int failedPinAttempts
        -boolean locked
        +verifyPin(String pin)
        +changePin(String currentPin, String newPin)
        +unlock()
        +getTotalBalance() BigDecimal
    }

    class Bank {
        -Map~String, Customer~ customers
        -Map~String, Account~ accounts
        +authenticate(String id, String pin) Customer
        +transfer(String src, String dst, BigDecimal amt, String pin)
        +applyMonthlyInterestToAllAccounts() Map
    }

    class TransactionLog {
        <<record>>
        +String transactionId
        +LocalDateTime timestamp
        +String accountNumber
        +TransactionType transactionType
        +TransactionStatus status
        +BigDecimal amount
        +BigDecimal resultingBalance
        +String description
    }

    InterestBearing <|.. Account
    Account <|-- SavingsAccount
    Account <|-- CheckingAccount
    Customer "1" o-- "*" Account : owns
    Account "1" *-- "*" TransactionLog : audits
    Bank "1" o-- "*" Customer : manages
    Bank "1" o-- "*" Account : tracks
```

---

## Project Structure

| File | Responsibility |
|---|---|
| `InterestBearing.java` | Interface contract for periodic interest computation and crediting |
| `Account.java` | Abstract account model with deposits, PIN-guarded withdrawals, transfers, interest simulation, and audit logging |
| `SavingsAccount.java` | Savings product (`4.50%` APY default, `$100.00` minimum balance default, no overdraft) |
| `CheckingAccount.java` | Checking product (`0.50%` APY default on positive balances, `$500.00` overdraft limit default) |
| `Customer.java` | Customer profile, owned account management, salted SHA-256 PIN verification, 3-attempt lockout, and PIN updates |
| `Bank.java` | Core banking registry for authentication, account creation, atomic transfers, and monthly interest batches |
| `ATM.java` | Interactive console ATM terminal (entry point `main`) |
| `TransactionLog.java` | Immutable Java 17 `record` representing a single financial or security audit entry |
| `TransactionType.java` | Enum of audited event types (`DEPOSIT`, `WITHDRAWAL`, `OVERDRAFT_WITHDRAWAL`, `TRANSFER_IN`, `TRANSFER_OUT`, `INTEREST_CREDITED`, `FAILED_WITHDRAWAL`, `FAILED_PIN`, `PIN_CHANGED`, `ACCOUNT_LOCKED`, `ACCOUNT_UNLOCKED`, etc.) |
| `TransactionStatus.java` | Enum (`SUCCESS`, `FAILED`) |
| `MoneyUtils.java` | Shared `BigDecimal` scaling, positive/non-negative validation, and US currency/percentage formatting |
| `BankingException.java` | Base checked exception for banking domain errors |
| `InsufficientFundsException.java` | Thrown when a debit exceeds available funds (carrying `accountNumber`, `requestedAmount`, `availableAmount`) |
| `InvalidPINException.java` | Thrown on malformed or incorrect PIN (carrying `remainingAttempts` and `accountLocked`) |
| `AccountLockedException.java` | Thrown when accessing or debiting a locked customer profile |
| `InvalidAmountException.java` | Thrown for null, zero, negative amounts, or invalid account policy parameters |
| `AccountNotFoundException.java` | Thrown when a customer ID or account number lookup fails |
| `BankingEngineTest.java` | Standalone 9-test unit and integration test suite (zero external dependencies) |

---

## Prerequisites & Running

- **Java Development Kit (JDK) 17 or higher** (`javac` and `java` available on `PATH`).

### Compile & Launch ATM (Windows PowerShell)

```powershell
javac -Xlint:all -Werror *.java
java ATM
```

### Compile & Launch ATM (macOS / Linux)

```bash
javac -Xlint:all -Werror *.java && java ATM
```

### Run Automated Test Suite

```powershell
java BankingEngineTest
```

Expected test summary: `9 passed, 0 failed.` covering savings minimum balance rules, checking overdraft allowance/rejection, polymorphic interest computation, salted PIN hashing and 3-strike lockout, PIN-guarded withdrawals, input validation, atomic transfers, audit trail immutability, and an end-to-end scripted `ATM` session.

---

## Pre-Seeded Demo Credentials

At startup, `ATM` seeds two sample customers for immediate testing (you can also register new customers from the main menu):

| Customer ID | Name | PIN | Accounts |
|---|---|---|---|
| `CUST-1001` | Aarav Sharma | `1234` | `CHK-1001` (Checking: `$1,500.00`, `$500.00` overdraft, `0.50%` APY)<br>`SAV-1001` (Savings: `$5,000.00`, `$100.00` min balance, `4.50%` APY) |
| `CUST-1002` | Priya Nair | `4321` | `CHK-2001` (Checking: `$750.00`, `$300.00` overdraft, `0.50%` APY)<br>`SAV-2001` (Savings: `$2,500.00`, `$200.00` min balance, `4.50%` APY) |

---

## Interactive ATM Capabilities

1. **Main Terminal Menu**:
   - Sign in using either a **Customer ID** (`CUST-1001`) or an **Account Number** (`CHK-1001`) + PIN.
   - Register a new customer and open a Checking or Savings account.
   - Execute a bank-wide monthly interest batch across all accounts.
   - Administratively unlock a locked customer profile after testing 3-strike lockout.
2. **Authenticated Session Menu**:
   - View polymorphic account summary and aggregate holdings.
   - Switch active account.
   - Deposit funds, PIN-authorized withdrawals (with overdraft notice), and PIN-authorized transfers.
   - Preview and credit single-month or multi-month compounded interest.
   - Inspect per-account or all-account `TransactionLog` audit trails.
   - Open additional accounts and change PIN.

### Sample Audit Trail Output

```text
--- AUDIT TRAIL: CHK-1001 (Checking) ---
TXN ID     | Timestamp           | Type                 | Status  |       Amount | Resulting Bal | Description
-------------------------------------------------------------------------------------
TXN-000001 | 2026-12-16 18:38:25 | Account Opened       | SUCCESS |    $1,500.00 |     $1,500.00 | Checking opened with initial deposit of $1,500.00
TXN-000005 | 2026-12-16 18:38:26 | Failed PIN Check     | FAILED  |        $0.00 |     $1,500.00 | Incorrect PIN entered. 2 attempt(s) remaining.
TXN-000007 | 2026-12-16 18:38:26 | Deposit              | SUCCESS |      $500.00 |     $2,000.00 | Cash/electronic deposit
TXN-000008 | 2026-12-16 18:38:26 | Overdraft Withdrawal | SUCCESS |    $2,100.00 |      -$100.00 | Withdrawal of $2,100.00 (Overdraft used: $100.00 / $500.00)
TXN-000009 | 2026-12-16 18:38:26 | Failed Withdrawal    | FAILED  |      $500.00 |      -$100.00 | Declined: Requested $500.00 exceeds available $400.00 (Overdraft limit: $500.00)
TXN-000012 | 2026-12-16 18:38:26 | Transfer In          | SUCCESS |      $200.00 |       $100.00 | Transfer received from SAV-1001
-------------------------------------------------------------------------------------
```
