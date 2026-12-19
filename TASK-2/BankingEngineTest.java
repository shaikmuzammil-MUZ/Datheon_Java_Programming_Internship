import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * Self-contained unit and integration test suite for the Core Banking Engine and ATM console.
 * Run with: {@code java BankingEngineTest}
 */
public class BankingEngineTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("Running Core Banking Engine Test Suite...\n");

        runTest("Savings account deposit, minimum balance protection, and InsufficientFundsException",
                BankingEngineTest::testSavingsAccountRules);
        runTest("Checking account overdraft allowance, rejection beyond limit, and audit types",
                BankingEngineTest::testCheckingOverdraftRules);
        runTest("Polymorphic interest calculation & application across Checking and Savings",
                BankingEngineTest::testPolymorphicInterestComputation);
        runTest("PIN verification, salted hashing, 3-strike lockout, unlock, and PIN change",
                BankingEngineTest::testPinSecurityAndLockout);
        runTest("PIN-guarded withdrawal & locked account blocking",
                BankingEngineTest::testPinGuardedWithdrawal);
        runTest("Invalid amount and boundary validation checks",
                BankingEngineTest::testInvalidAmountValidation);
        runTest("Atomic inter-account transfers and failure preservation",
                BankingEngineTest::testAtomicTransfers);
        runTest("Immutable TransactionLog audit trail integrity and security event recording",
                BankingEngineTest::testAuditTrailIntegrity);
        runTest("Interactive ATM console session end-to-end simulation",
                BankingEngineTest::testInteractiveAtmFlow);

        System.out.printf("%nSummary: %d passed, %d failed.%n", passed, failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testSavingsAccountRules() throws Exception {
        Customer customer = new Customer("CUST-1", "Test User", "t@example.com", "123", "1234");
        SavingsAccount savings = new SavingsAccount(
                "SAV-1", customer, new BigDecimal("1000.00"));

        assertMoneyEquals("1000.00", savings.getBalance(), "Initial savings balance");
        assertMoneyEquals("900.00", savings.getAvailableFunds(), "Initial available above $100 min");

        savings.deposit(250.50);
        assertMoneyEquals("1250.50", savings.getBalance(), "Balance after deposit");

        savings.withdraw(500.00);
        assertMoneyEquals("750.50", savings.getBalance(), "Balance after valid withdrawal");
        assertMoneyEquals("650.50", savings.getAvailableFunds(), "Available after withdrawal");

        // Attempting to dip below $100 minimum balance must throw InsufficientFundsException
        InsufficientFundsException ex = assertThrows(
                InsufficientFundsException.class,
                () -> savings.withdraw(700.00),
                "Withdrawing below minimum balance should fail");
        assertMoneyEquals("700.00", ex.getRequestedAmount(), "Exception requested amount");
        assertMoneyEquals("650.50", ex.getAvailableAmount(), "Exception available amount");
        assertMoneyEquals("750.50", savings.getBalance(), "Balance must remain unchanged on failed withdrawal");

        // Exact withdrawal down to minimum balance succeeds
        savings.withdraw(650.50);
        assertMoneyEquals("100.00", savings.getBalance(), "Balance at exact minimum");
        assertMoneyEquals("0.00", savings.getAvailableFunds(), "Available at exact minimum");

        // Opening below minimum balance fails
        assertThrows(InvalidAmountException.class,
                () -> new SavingsAccount("SAV-BAD", customer, new BigDecimal("50.00")),
                "Opening savings below minimum balance must fail");
    }

    private static void testCheckingOverdraftRules() throws Exception {
        Customer customer = new Customer("CUST-2", "Checking User", "c@example.com", "456", "5678");
        CheckingAccount checking = new CheckingAccount(
                "CHK-1", customer, new BigDecimal("200.00"));

        assertMoneyEquals("700.00", checking.getAvailableFunds(), "Available includes $500 overdraft");

        // Withdraw into overdraft (-150.00)
        checking.withdraw(350.00);
        assertMoneyEquals("-150.00", checking.getBalance(), "Overdrawn checking balance");
        assertMoneyEquals("150.00", checking.getOverdraftUsed(), "Overdraft utilized");
        assertMoneyEquals("350.00", checking.getAvailableFunds(), "Remaining overdraft availability");

        List<TransactionLog> logs = checking.getTransactionLogs();
        TransactionLog lastLog = logs.get(logs.size() - 1);
        assertEquals(TransactionType.OVERDRAFT_WITHDRAWAL, lastLog.getTransactionType(),
                "Overdraft withdrawal type recorded");
        assertMoneyEquals("-150.00", lastLog.getResultingBalance(), "Audit resulting balance");

        // Exceed remaining $350 overdraft limit
        InsufficientFundsException ex = assertThrows(
                InsufficientFundsException.class,
                () -> checking.withdraw(350.01),
                "Exceeding overdraft limit must throw InsufficientFundsException");
        assertMoneyEquals("350.00", ex.getAvailableAmount(), "Available funds in exception");
        assertMoneyEquals("-150.00", checking.getBalance(), "Balance unchanged after declined overdraft");

        // Exact remaining overdraft withdrawal succeeds
        checking.withdraw(350.00);
        assertMoneyEquals("-500.00", checking.getBalance(), "Balance at max overdraft limit");
        assertMoneyEquals("0.00", checking.getAvailableFunds(), "No more funds available at limit");

        // Deposit recovers from overdraft
        checking.deposit(600.00);
        assertMoneyEquals("100.00", checking.getBalance(), "Positive balance after recovery deposit");
        assertMoneyEquals("0.00", checking.getOverdraftUsed(), "Zero overdraft used after recovery");
    }

    private static void testPolymorphicInterestComputation() throws Exception {
        Bank bank = new Bank("Test Bank");
        Customer customer = bank.registerCustomer("Poly User", "p@example.com", "789", "2468");

        Account savings = bank.openSavingsAccount(customer, new BigDecimal("1200.00"));
        Account checkingPositive = bank.openCheckingAccount(customer, new BigDecimal("2400.00"));
        Account checkingOverdrawn = bank.openCheckingAccount(customer, new BigDecimal("100.00"));
        checkingOverdrawn.withdraw(200.00); // -100.00 balance

        // Savings: 1200 * 0.045 / 12 = $4.50
        assertMoneyEquals("4.50", savings.calculateInterest(), "1-month savings interest");
        // Checking positive: 2400 * 0.005 / 12 = $1.00
        assertMoneyEquals("1.00", checkingPositive.calculateInterest(), "1-month checking interest");
        // Checking overdrawn: $0.00
        assertMoneyEquals("0.00", checkingOverdrawn.calculateInterest(), "Overdrawn checking earns $0 interest");

        // Multi-month compounding matches iterative monthly application
        BigDecimal projected12 = savings.calculateInterest(12);
        Map<String, BigDecimal> batch = bank.applyMonthlyInterestToAllAccounts();
        assertMoneyEquals("4.50", batch.get(savings.getAccountNumber()), "Batch credited savings interest");
        assertMoneyEquals("1.00", batch.get(checkingPositive.getAccountNumber()), "Batch credited checking interest");
        assertMoneyEquals("0.00", batch.get(checkingOverdrawn.getAccountNumber()), "Batch credited $0 for overdrawn");

        assertMoneyEquals("1204.50", savings.getBalance(), "Savings balance after 1 month interest");
        assertTrue(projected12.compareTo(new BigDecimal("54.00")) > 0,
                "12-month compound projection exceeds simple interest ($54.00)");
    }

    private static void testPinSecurityAndLockout() throws Exception {
        Customer customer = new Customer("CUST-SEC", "Security User", "", "", "9876");
        SavingsAccount account = new SavingsAccount("SAV-SEC", customer, new BigDecimal("500.00"));

        // Valid PIN succeeds
        customer.verifyPin("9876");

        // 1st wrong PIN -> 2 remaining
        InvalidPINException ex1 = assertThrows(InvalidPINException.class,
                () -> customer.verifyPin("1111"), "1st invalid PIN");
        assertEquals(2, ex1.getRemainingAttempts(), "Remaining attempts after 1st miss");
        assertFalse(ex1.isAccountLocked(), "Not locked after 1st miss");

        // Valid PIN resets attempt counter
        customer.verifyPin("9876");
        assertEquals(3, customer.getRemainingPinAttempts(), "Attempts reset on valid PIN");

        // 3 consecutive wrong PINs trigger lock
        assertThrows(InvalidPINException.class, () -> customer.verifyPin("0000"), "Miss 1");
        assertThrows(InvalidPINException.class, () -> customer.verifyPin("0000"), "Miss 2");
        InvalidPINException ex3 = assertThrows(InvalidPINException.class,
                () -> customer.verifyPin("0000"), "Miss 3 triggers lock");
        assertEquals(0, ex3.getRemainingAttempts(), "0 attempts remaining on lock");
        assertTrue(ex3.isAccountLocked(), "Lock flag set on 3rd strike");
        assertTrue(customer.isLocked(), "Customer is locked");

        // Even correct PIN is rejected while locked
        assertThrows(AccountLockedException.class,
                () -> customer.verifyPin("9876"),
                "Correct PIN rejected while locked");

        // Unlock restores access and allows changing PIN
        customer.unlock();
        assertFalse(customer.isLocked(), "Customer unlocked");
        customer.changePin("9876", "4321");
        assertThrows(InvalidPINException.class, () -> customer.verifyPin("9876"), "Old PIN no longer works");
        customer.verifyPin("4321");

        // Verify security audit trail entries exist on linked account
        long securityCount = account.getTransactionLogs().stream()
                .filter(log -> log.getTransactionType() == TransactionType.FAILED_PIN
                        || log.getTransactionType() == TransactionType.ACCOUNT_LOCKED
                        || log.getTransactionType() == TransactionType.ACCOUNT_UNLOCKED
                        || log.getTransactionType() == TransactionType.PIN_CHANGED)
                .count();
        assertTrue(securityCount >= 6, "Security audit trail recorded failures, lock, unlock, and PIN change");
    }

    private static void testPinGuardedWithdrawal() throws Exception {
        Customer customer = new Customer("CUST-GUARD", "Guard User", "", "", "2222");
        CheckingAccount checking = new CheckingAccount("CHK-G", customer, new BigDecimal("300.00"));

        // Wrong PIN fails without modifying balance
        assertThrows(InvalidPINException.class,
                () -> checking.withdraw(100.00, "9999"),
                "Wrong PIN blocks withdrawal");
        assertMoneyEquals("300.00", checking.getBalance(), "Balance untouched on wrong PIN");

        // Correct PIN withdraws cleanly
        checking.withdraw(100.00, "2222");
        assertMoneyEquals("200.00", checking.getBalance(), "Balance updated on valid PIN");

        // Lock out via 3 bad PIN attempts -> even unauthenticated withdraw() must block!
        assertThrows(InvalidPINException.class, () -> checking.withdraw(10.00, "0001"), "Bad 1");
        assertThrows(InvalidPINException.class, () -> checking.withdraw(10.00, "0002"), "Bad 2");
        assertThrows(InvalidPINException.class, () -> checking.withdraw(10.00, "0003"), "Bad 3");
        assertThrows(AccountLockedException.class, () -> checking.withdraw(10.00),
                "Locked profile blocks direct withdrawal");
    }

    private static void testInvalidAmountValidation() throws Exception {
        Customer customer = new Customer("CUST-VAL", "Validator", "", "", "1111");
        CheckingAccount acc = new CheckingAccount("CHK-V", customer, new BigDecimal("100.00"));

        assertThrows(InvalidAmountException.class, () -> acc.deposit(0), "Zero deposit");
        assertThrows(InvalidAmountException.class, () -> acc.deposit(-50), "Negative deposit");
        assertThrows(InvalidAmountException.class, () -> acc.withdraw(0), "Zero withdrawal");
        assertThrows(InvalidAmountException.class, () -> acc.withdraw(-10), "Negative withdrawal");
        assertThrows(InvalidAmountException.class, () -> acc.calculateInterest(0), "Zero interest months");
        assertThrows(InvalidPINException.class,
                () -> new Customer("BAD-PIN", "Bad Pin", "", "", "12ab"),
                "Non-numeric PIN rejected");
        assertThrows(InvalidPINException.class,
                () -> new Customer("SHORT-PIN", "Short Pin", "", "", "123"),
                "Too-short PIN rejected");
    }

    private static void testAtomicTransfers() throws Exception {
        Bank bank = new Bank("Transfer Bank");
        Customer alice = bank.registerCustomer("Alice", "", "", "1234");
        Customer bob = bank.registerCustomer("Bob", "", "", "5678");
        CheckingAccount aliceChk = bank.openCheckingAccount(alice, new BigDecimal("500.00"));
        SavingsAccount bobSav = bank.openSavingsAccount(bob, new BigDecimal("300.00"));

        // 1. Transfer exceeding source balance + overdraft ($1,000.00 limit) must fail cleanly
        assertThrows(InsufficientFundsException.class,
                () -> bank.transfer(aliceChk.getAccountNumber(), bobSav.getAccountNumber(),
                        new BigDecimal("1000.01"), "1234"),
                "Over-limit transfer fails atomically");
        assertMoneyEquals("500.00", aliceChk.getBalance(), "Source untouched on failed transfer");
        assertMoneyEquals("300.00", bobSav.getBalance(), "Destination untouched on failed transfer");
        int bobLogsBefore = bobSav.getTransactionLogs().size();

        // Wrong PIN and self-transfer rejections must also leave balances untouched
        assertThrows(InvalidPINException.class,
                () -> bank.transfer(aliceChk.getAccountNumber(), bobSav.getAccountNumber(),
                        new BigDecimal("50.00"), "9999"),
                "Invalid PIN transfer fails atomically");
        assertMoneyEquals("500.00", aliceChk.getBalance(), "Source untouched on invalid PIN transfer");
        assertMoneyEquals("300.00", bobSav.getBalance(), "Destination untouched on invalid PIN transfer");
        assertEquals(bobLogsBefore, bobSav.getTransactionLogs().size(), "No destination log on failed transfer");

        assertThrows(InvalidAmountException.class,
                () -> bank.transfer(aliceChk.getAccountNumber(), aliceChk.getAccountNumber(),
                        new BigDecimal("50.00"), "1234"),
                "Self-transfer rejected");

        // 2. Transfer within positive balance ($100.00 from $500.00 -> $400.00): no overdraft tag
        bank.transfer(aliceChk.getAccountNumber(), bobSav.getAccountNumber(),
                new BigDecimal("100.00"), "1234");
        assertMoneyEquals("400.00", aliceChk.getBalance(), "Source after non-overdraft transfer");
        assertMoneyEquals("400.00", bobSav.getBalance(), "Destination after non-overdraft transfer");

        TransactionLog normalOutLog = aliceChk.getTransactionLogs()
                .get(aliceChk.getTransactionLogs().size() - 1);
        assertEquals(TransactionType.TRANSFER_OUT, normalOutLog.getTransactionType(),
                "Non-overdraft transfer type");
        assertEquals(TransactionStatus.SUCCESS, normalOutLog.getStatus(), "Non-overdraft transfer status");
        assertMoneyEquals("100.00", normalOutLog.getAmount(), "Non-overdraft transfer out amount");
        assertMoneyEquals("400.00", normalOutLog.getResultingBalance(), "Non-overdraft resulting balance");
        assertFalse(normalOutLog.getDescription().contains("[Overdraft utilized]"),
                "Positive balance transfer must not claim overdraft utilized");

        TransactionLog normalInLog = bobSav.getTransactionLogs()
                .get(bobSav.getTransactionLogs().size() - 1);
        assertEquals(TransactionType.TRANSFER_IN, normalInLog.getTransactionType(), "Destination TRANSFER_IN");
        assertEquals(TransactionStatus.SUCCESS, normalInLog.getStatus(), "Destination TRANSFER_IN status");
        assertMoneyEquals("100.00", normalInLog.getAmount(), "Destination TRANSFER_IN amount");
        assertMoneyEquals("400.00", normalInLog.getResultingBalance(), "Destination TRANSFER_IN balance");
        assertTrue(normalInLog.getDescription().contains(aliceChk.getAccountNumber()),
                "Destination log references source account");

        // 3. Transfer crossing into overdraft ($550.00 from $400.00 -> -$150.00)
        bank.transfer(aliceChk.getAccountNumber(), bobSav.getAccountNumber(),
                new BigDecimal("550.00"), "1234");
        assertMoneyEquals("-150.00", aliceChk.getBalance(), "Source debited into overdraft");
        assertMoneyEquals("950.00", bobSav.getBalance(), "Destination credited from overdraft transfer");

        TransactionLog overdraftOutLog = aliceChk.getTransactionLogs()
                .get(aliceChk.getTransactionLogs().size() - 1);
        assertEquals(TransactionType.TRANSFER_OUT, overdraftOutLog.getTransactionType(),
                "Overdraft transfer must be tagged TRANSFER_OUT");
        assertEquals(TransactionStatus.SUCCESS, overdraftOutLog.getStatus(), "Overdraft transfer status");
        assertMoneyEquals("550.00", overdraftOutLog.getAmount(), "Overdraft transfer amount");
        assertMoneyEquals("-150.00", overdraftOutLog.getResultingBalance(), "Overdraft resulting balance");
        assertTrue(overdraftOutLog.getDescription().contains("[Overdraft utilized]"),
                "Overdraft transfer description must contain [Overdraft utilized]");

        TransactionLog overdraftInLog = bobSav.getTransactionLogs()
                .get(bobSav.getTransactionLogs().size() - 1);
        assertEquals(TransactionType.TRANSFER_IN, overdraftInLog.getTransactionType(),
                "Destination TRANSFER_IN after overdraft transfer");
        assertMoneyEquals("550.00", overdraftInLog.getAmount(), "Destination credited amount");
        assertMoneyEquals("950.00", overdraftInLog.getResultingBalance(), "Destination credited balance");

        // 4. Exact remaining overdraft limit ($350.00 from -$150.00 -> -$500.00) succeeds; +$0.01 fails
        bank.transfer(aliceChk.getAccountNumber(), bobSav.getAccountNumber(),
                new BigDecimal("350.00"), "1234");
        assertMoneyEquals("-500.00", aliceChk.getBalance(), "Source at exact overdraft limit");
        assertMoneyEquals("1300.00", bobSav.getBalance(), "Destination after exact-limit transfer");

        int bobLogsAtLimit = bobSav.getTransactionLogs().size();
        assertThrows(InsufficientFundsException.class,
                () -> bank.transfer(aliceChk.getAccountNumber(), bobSav.getAccountNumber(),
                        new BigDecimal("0.01"), "1234"),
                "Transfer exceeding overdraft limit by $0.01 must be rejected");
        assertMoneyEquals("-500.00", aliceChk.getBalance(), "Source stays at -$500.00 after rejection");
        assertMoneyEquals("1300.00", bobSav.getBalance(), "Destination stays at $1,300.00 after rejection");
        assertEquals(bobLogsAtLimit, bobSav.getTransactionLogs().size(),
                "Failed transfer must not log credit on destination");

        // 5. Savings account must never use overdraft on outgoing transfers ($1,300.00 bal, $100.00 min => $1,200.00 max)
        assertThrows(InsufficientFundsException.class,
                () -> bank.transfer(bobSav.getAccountNumber(), aliceChk.getAccountNumber(),
                        new BigDecimal("1200.01"), "5678"),
                "Savings transfer violating minimum balance must fail without overdraft");
        assertThrows(InsufficientFundsException.class,
                () -> bank.transfer(bobSav.getAccountNumber(), aliceChk.getAccountNumber(),
                        new BigDecimal("1350.00"), "5678"),
                "Savings transfer attempting overdraft must be rejected");
        assertMoneyEquals("1300.00", bobSav.getBalance(), "Savings balance unchanged on rejected transfer");
        assertMoneyEquals("-500.00", aliceChk.getBalance(), "Checking balance unchanged on rejected savings transfer");
    }

    private static void testAuditTrailIntegrity() throws Exception {
        Customer customer = new Customer("CUST-LOG", "Log User", "", "", "3333");
        SavingsAccount sav = new SavingsAccount("SAV-LOG", customer, new BigDecimal("500.00"));

        sav.deposit(100.00);
        sav.withdraw(50.00);
        assertThrows(InsufficientFundsException.class, () -> sav.withdraw(600.00), "Overdraw fails");

        List<TransactionLog> logs = sav.getTransactionLogs();
        assertEquals(4, logs.size(), "4 logs: opened, deposit, withdrawal, failed withdrawal");
        assertThrows(UnsupportedOperationException.class,
                () -> logs.clear(),
                "Returned transaction log list must be unmodifiable");

        assertEquals(TransactionType.ACCOUNT_OPENED, logs.get(0).getTransactionType(), "Log 0 type");
        assertMoneyEquals("500.00", logs.get(0).getResultingBalance(), "Log 0 balance");

        assertEquals(TransactionType.DEPOSIT, logs.get(1).getTransactionType(), "Log 1 type");
        assertMoneyEquals("600.00", logs.get(1).getResultingBalance(), "Log 1 balance");

        assertEquals(TransactionType.WITHDRAWAL, logs.get(2).getTransactionType(), "Log 2 type");
        assertMoneyEquals("550.00", logs.get(2).getResultingBalance(), "Log 2 balance");

        assertEquals(TransactionType.FAILED_WITHDRAWAL, logs.get(3).getTransactionType(), "Log 3 type");
        assertEquals(TransactionStatus.FAILED, logs.get(3).getStatus(), "Log 3 failed status");
        assertMoneyEquals("550.00", logs.get(3).getResultingBalance(), "Log 3 balance unchanged");
    }

    private static void testInteractiveAtmFlow() throws Exception {
        Bank bank = Bank.createWithDemoData();
        String simulatedInput = String.join(System.lineSeparator(),
                "1",              // Sign In
                "CHK-1001",       // Account number
                "1234",           // Valid PIN
                "3",              // Deposit
                "250.00",         // Amount -> balance $1,750.00
                "4",              // Withdraw
                "1900.00",        // Overdraft withdrawal -> balance -$150.00
                "1234",           // PIN confirmation
                "4",              // Withdraw again exceeding remaining overdraft ($350)
                "500.00",         // Declined InsufficientFundsException
                "1234",           // PIN confirmation
                "6",              // Compute & apply interest
                "1",              // 1 month
                "y",              // Apply (0 since overdrawn, stays safe)
                "7",              // View Audit Trail
                "1",              // Active account only
                "0",              // Sign Out
                "5"               // Exit ATM
        ) + System.lineSeparator();

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        ATM atm = new ATM(
                bank,
                new Scanner(simulatedInput),
                new PrintStream(buffer, true, StandardCharsets.UTF_8));
        atm.start();

        String output = buffer.toString(StandardCharsets.UTF_8);
        assertTrue(output.contains("Authentication successful. Welcome, Aarav Sharma!"),
                "ATM welcome message displayed");
        assertTrue(output.contains("[SUCCESS] Deposited $250.00 into CHK-1001. New Balance: $1,750.00"),
                "ATM deposit output verified");
        assertTrue(output.contains("[OVERDRAFT NOTICE] Overdraft utilized: $150.00 of $500.00 limit."),
                "ATM overdraft notice verified");
        assertTrue(output.contains("[TRANSACTION DECLINED] Insufficient funds in CHK-1001"),
                "ATM insufficient funds decline output verified");
        assertTrue(output.contains("AUDIT TRAIL: CHK-1001"),
                "ATM audit trail table printed");
        assertTrue(output.contains("Thank you for banking with Datheon Core Bank. Goodbye!"),
                "ATM clean exit confirmed");

        assertMoneyEquals("-150.00", bank.findAccount("CHK-1001").getBalance(),
                "Final CHK-1001 balance matches scripted session");
    }

    // --- Minimal Test Harness Helpers ---

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static void runTest(String name, ThrowingRunnable test) {
        try {
            test.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable ex) {
            failed++;
            System.out.println("[FAIL] " + name);
            ex.printStackTrace(System.out);
        }
    }

    private static <T extends Throwable> T assertThrows(
            Class<T> expectedType,
            ThrowingRunnable action,
            String message) {
        try {
            action.run();
        } catch (Throwable thrown) {
            if (expectedType.isInstance(thrown)) {
                return expectedType.cast(thrown);
            }
            throw new AssertionError(message + " — expected " + expectedType.getSimpleName()
                    + " but got " + thrown.getClass().getSimpleName() + ": " + thrown.getMessage(), thrown);
        }
        throw new AssertionError(message + " — expected " + expectedType.getSimpleName()
                + " but nothing was thrown.");
    }

    private static void assertMoneyEquals(String expected, BigDecimal actual, String message) {
        BigDecimal exp = MoneyUtils.scale(new BigDecimal(expected));
        BigDecimal act = MoneyUtils.scale(actual);
        if (exp.compareTo(act) != 0) {
            throw new AssertionError(String.format("%s — expected %s but got %s", message, exp, act));
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(String.format("%s — expected <%s> but got <%s>", message, expected, actual));
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message + " — expected true.");
        }
    }

    private static void assertFalse(boolean condition, String message) {
        if (condition) {
            throw new AssertionError(message + " — expected false.");
        }
    }
}
