import java.io.PrintStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * Interactive banking console application demonstrating core banking operations,
 * custom exception handling, PIN security/lockout, overdraft rules, interest calculation,
 * and immutable transaction audit trails.
 */
public class ATM {

    private static final String DIVIDER =
            "=====================================================================================";
    private static final String SUB_DIVIDER =
            "-------------------------------------------------------------------------------------";

    private final Bank bank;
    private final Scanner scanner;
    private final PrintStream out;

    /**
     * Internal control-flow exception used when input reaches EOF cleanly.
     */
    private static final class EndOfInputException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /**
     * Constructs an ATM backed by a demo-seeded bank and standard console I/O.
     */
    public ATM() {
        this(Bank.createWithDemoData(), new Scanner(System.in), System.out);
    }

    /**
     * Constructs an ATM with injectable bank engine and I/O streams for testing.
     *
     * @param bank core banking engine
     * @param scanner input scanner
     * @param out output print stream
     */
    public ATM(Bank bank, Scanner scanner, PrintStream out) {
        this.bank = bank;
        this.scanner = scanner;
        this.out = out;
    }

    public static void main(String[] args) {
        new ATM().start();
    }

    /**
     * Starts the interactive ATM loop until the user exits or input stream closes.
     */
    public void start() {
        printWelcomeBanner();
        try {
            boolean running = true;
            while (running) {
                printMainMenu();
                String choice = readLine("Select option [1-5]: ");
                switch (choice) {
                    case "1" -> handleSignIn();
                    case "2" -> handleCustomerRegistration();
                    case "3" -> handleMonthlyInterestBatch();
                    case "4" -> handleUnlockCustomer();
                    case "5" -> {
                        out.println("\nThank you for banking with " + bank.getBankName() + ". Goodbye!");
                        running = false;
                    }
                    default -> out.println("Invalid option. Please choose 1 to 5.");
                }
            }
        } catch (EndOfInputException ignored) {
            out.println("\nInput stream closed. Exiting ATM session.");
        }
    }

    private void printWelcomeBanner() {
        out.println(DIVIDER);
        out.println("  " + bank.getBankName().toUpperCase() + " — INTERACTIVE ATM & CORE BANKING ENGINE");
        out.println(DIVIDER);
        out.println("Demo Accounts Available (or register a new customer via option 2):");
        for (Customer customer : bank.getAllCustomers()) {
            out.printf("  Customer: %-10s | %-14s | Accounts: ",
                    customer.getCustomerId(), customer.getFullName());
            List<Account> accts = customer.getAccounts();
            for (int i = 0; i < accts.size(); i++) {
                Account a = accts.get(i);
                out.printf("%s (%s %s)",
                        a.getAccountNumber(),
                        a.getAccountType(),
                        MoneyUtils.format(a.getBalance()));
                if (i < accts.size() - 1) {
                    out.print(", ");
                }
            }
            String pinHint = "CUST-1001".equals(customer.getCustomerId()) ? "1234"
                    : ("CUST-1002".equals(customer.getCustomerId()) ? "4321" : "configured");
            out.printf(" | PIN: %s%n", pinHint);
        }
        out.println(DIVIDER);
    }

    private void printMainMenu() {
        out.println("\n--- MAIN TERMINAL MENU ---");
        out.println("1. Sign In (Customer ID or Account Number + PIN)");
        out.println("2. Register New Customer & Open Account");
        out.println("3. Run Monthly Interest Batch (All Accounts)");
        out.println("4. Unlock Locked Customer Profile (Admin Demo)");
        out.println("5. Exit ATM");
    }

    private void handleSignIn() {
        String identifier = readNonBlankLine("Enter Customer ID or Account Number (e.g., CUST-1001 / CHK-1001): ");
        String pin = readNonBlankLine("Enter PIN: ");

        try {
            Customer customer = bank.authenticate(identifier, pin);
            Account activeAccount = resolveInitialActiveAccount(customer, identifier);
            out.printf("%nAuthentication successful. Welcome, %s!%n", customer.getFullName());
            runCustomerSession(customer, activeAccount);
        } catch (AccountNotFoundException | InvalidPINException | AccountLockedException ex) {
            out.println("\n[SECURITY ALERT] " + ex.getMessage());
        }
    }

    private Account resolveInitialActiveAccount(Customer customer, String identifier) {
        for (Account account : customer.getAccounts()) {
            if (account.getAccountNumber().equalsIgnoreCase(identifier.trim())) {
                return account;
            }
        }
        return customer.getAccounts().isEmpty() ? null : customer.getAccounts().get(0);
    }

    private void handleCustomerRegistration() {
        out.println("\n--- NEW CUSTOMER REGISTRATION ---");
        String fullName = readNonBlankLine("Full Name: ");
        String email = readLine("Email (optional): ");
        String phone = readLine("Phone (optional): ");
        String pin = readNonBlankLine("Choose a 4-6 digit numeric PIN: ");

        Customer created;
        try {
            created = bank.registerCustomer(fullName, email, phone, pin);
        } catch (InvalidPINException | IllegalArgumentException ex) {
            out.println("[ERROR] Registration failed: " + ex.getMessage());
            return;
        }

        out.println("Customer profile created with ID: " + created.getCustomerId());
        Account opened = promptOpenAccountFor(created);
        if (opened != null) {
            out.println("Successfully opened: " + opened.getAccountSummary());
            String enterNow = readLine("Sign in to this account now? (y/n): ");
            if ("y".equalsIgnoreCase(enterNow) || "yes".equalsIgnoreCase(enterNow)) {
                runCustomerSession(created, opened);
            }
        }
    }

    private void handleMonthlyInterestBatch() {
        out.println("\n--- MONTHLY INTEREST BATCH PROCESSING ---");
        Map<String, BigDecimal> credits = bank.applyMonthlyInterestToAllAccounts();
        if (credits.isEmpty()) {
            out.println("No accounts registered.");
            return;
        }
        for (Map.Entry<String, BigDecimal> entry : credits.entrySet()) {
            try {
                Account acc = bank.findAccount(entry.getKey());
                out.printf("%-10s (%-8s) | Credited: %10s | New Balance: %12s%n",
                        acc.getAccountNumber(),
                        acc.getAccountType(),
                        MoneyUtils.format(entry.getValue()),
                        MoneyUtils.format(acc.getBalance()));
            } catch (AccountNotFoundException ignored) {
                // Should not occur for accounts iterated directly from bank registry
            }
        }
    }

    private void handleUnlockCustomer() {
        String customerId = readNonBlankLine("Enter Customer ID to unlock (e.g., CUST-1001): ");
        try {
            Customer customer = bank.findCustomer(customerId);
            if (!customer.isLocked()) {
                out.println("Customer " + customer.getCustomerId() + " is already active (not locked).");
                return;
            }
            customer.unlock();
            out.println("Customer " + customer.getCustomerId() + " (" + customer.getFullName() + ") unlocked.");
        } catch (AccountNotFoundException ex) {
            out.println("[ERROR] " + ex.getMessage());
        }
    }

    private void runCustomerSession(Customer customer, Account initialAccount) {
        Account activeAccount = initialAccount;
        boolean signedIn = true;

        while (signedIn) {
            if (customer.isLocked()) {
                out.println("\n[SECURITY NOTICE] Session terminated because your profile was locked.");
                break;
            }

            printSessionHeader(customer, activeAccount);
            printCustomerMenu();

            String choice = readLine("Choose action [0-9]: ");
            switch (choice) {
                case "1" -> printAccountsOverview(customer);
                case "2" -> activeAccount = handleSwitchAccount(customer, activeAccount);
                case "3" -> handleDeposit(activeAccount);
                case "4" -> {
                    handleWithdraw(activeAccount);
                    if (customer.isLocked()) {
                        signedIn = false;
                    }
                }
                case "5" -> {
                    handleTransfer(activeAccount);
                    if (customer.isLocked()) {
                        signedIn = false;
                    }
                }
                case "6" -> handleInterestCalculation(activeAccount);
                case "7" -> handleViewAuditTrail(customer, activeAccount);
                case "8" -> {
                    Account newlyOpened = promptOpenAccountFor(customer);
                    if (newlyOpened != null) {
                        activeAccount = newlyOpened;
                        out.println("Switched active account to " + newlyOpened.getAccountNumber());
                    }
                }
                case "9" -> {
                    handleChangePin(customer);
                    if (customer.isLocked()) {
                        signedIn = false;
                    }
                }
                case "0" -> {
                    out.println("Signed out cleanly. Returning to Main Menu.");
                    signedIn = false;
                }
                default -> out.println("Invalid selection. Please enter a number from 0 to 9.");
            }
        }
    }

    private void printSessionHeader(Customer customer, Account activeAccount) {
        out.println("\n" + DIVIDER);
        out.printf("SESSION: %s (%s) | Total Holdings: %s%n",
                customer.getFullName(),
                customer.getCustomerId(),
                MoneyUtils.format(customer.getTotalBalance()));
        if (activeAccount != null) {
            out.println("ACTIVE : " + activeAccount.getAccountSummary());
        } else {
            out.println("ACTIVE : No accounts open yet (use option 8 to open an account).");
        }
        out.println(DIVIDER);
    }

    private void printCustomerMenu() {
        out.println("1. View All Accounts Summary");
        out.println("2. Switch Active Account");
        out.println("3. Deposit Funds");
        out.println("4. Withdraw Funds (PIN Authorized)");
        out.println("5. Transfer Funds (PIN Authorized)");
        out.println("6. Compute & Apply Interest");
        out.println("7. View Transaction Audit Trail");
        out.println("8. Open Additional Checking/Savings Account");
        out.println("9. Change PIN");
        out.println("0. Sign Out");
    }

    private void printAccountsOverview(Customer customer) {
        out.println("\n--- CUSTOMER ACCOUNTS SUMMARY ---");
        List<Account> accts = customer.getAccounts();
        if (accts.isEmpty()) {
            out.println("No accounts found.");
            return;
        }
        for (int i = 0; i < accts.size(); i++) {
            out.printf("[%d] %s%n", i + 1, accts.get(i).getAccountSummary());
        }
        out.println("Aggregate Customer Balance: " + MoneyUtils.format(customer.getTotalBalance()));
    }

    private Account handleSwitchAccount(Customer customer, Account current) {
        List<Account> accts = customer.getAccounts();
        if (accts.isEmpty()) {
            out.println("You have no accounts to select.");
            return current;
        }
        printAccountsOverview(customer);
        String selection = readNonBlankLine("Enter account number or index [1-" + accts.size() + "]: ");

        try {
            int idx = Integer.parseInt(selection);
            if (idx >= 1 && idx <= accts.size()) {
                Account picked = accts.get(idx - 1);
                out.println("Active account set to " + picked.getAccountNumber());
                return picked;
            }
        } catch (NumberFormatException ignored) {
            // Try account number lookup below
        }

        try {
            Account picked = customer.getAccount(selection);
            out.println("Active account set to " + picked.getAccountNumber());
            return picked;
        } catch (AccountNotFoundException ex) {
            out.println("[ERROR] " + ex.getMessage());
            return current;
        }
    }

    private void handleDeposit(Account activeAccount) {
        if (!requireActiveAccount(activeAccount)) {
            return;
        }
        BigDecimal amount = readMoneyAmount("Enter deposit amount ($): ");
        try {
            activeAccount.deposit(amount);
            out.printf("[SUCCESS] Deposited %s into %s. New Balance: %s%n",
                    MoneyUtils.format(amount),
                    activeAccount.getAccountNumber(),
                    MoneyUtils.format(activeAccount.getBalance()));
        } catch (InvalidAmountException ex) {
            out.println("[DECLINED] " + ex.getMessage());
        }
    }

    private void handleWithdraw(Account activeAccount) {
        if (!requireActiveAccount(activeAccount)) {
            return;
        }
        out.printf("Current Balance: %s | Maximum Available to Withdraw: %s%n",
                MoneyUtils.format(activeAccount.getBalance()),
                MoneyUtils.format(activeAccount.getAvailableFunds()));
        BigDecimal amount = readMoneyAmount("Enter withdrawal amount ($): ");
        String pin = readNonBlankLine("Enter PIN to authorize withdrawal: ");

        try {
            activeAccount.withdraw(amount, pin);
            out.printf("[SUCCESS] Withdrew %s from %s. New Balance: %s%n",
                    MoneyUtils.format(amount),
                    activeAccount.getAccountNumber(),
                    MoneyUtils.format(activeAccount.getBalance()));
            if (activeAccount instanceof CheckingAccount checking
                    && checking.getOverdraftUsed().compareTo(BigDecimal.ZERO) > 0) {
                out.printf("[OVERDRAFT NOTICE] Overdraft utilized: %s of %s limit.%n",
                        MoneyUtils.format(checking.getOverdraftUsed()),
                        MoneyUtils.format(checking.getOverdraftLimit()));
            }
        } catch (InvalidPINException | AccountLockedException ex) {
            out.println("[SECURITY DECLINED] " + ex.getMessage());
        } catch (InsufficientFundsException | InvalidAmountException ex) {
            out.println("[TRANSACTION DECLINED] " + ex.getMessage());
        }
    }

    private void handleTransfer(Account activeAccount) {
        if (!requireActiveAccount(activeAccount)) {
            return;
        }
        out.printf("Source Account: %s (Available: %s)%n",
                activeAccount.getAccountNumber(),
                MoneyUtils.format(activeAccount.getAvailableFunds()));
        String destAccNum = readNonBlankLine("Enter destination account number (e.g., SAV-1001): ");
        BigDecimal amount = readMoneyAmount("Enter transfer amount ($): ");
        String pin = readNonBlankLine("Enter PIN to authorize transfer: ");

        try {
            bank.transfer(activeAccount.getAccountNumber(), destAccNum, amount, pin);
            Account dest = bank.findAccount(destAccNum);
            out.printf("[SUCCESS] Transferred %s from %s to %s.%n",
                    MoneyUtils.format(amount),
                    activeAccount.getAccountNumber(),
                    dest.getAccountNumber());
            out.printf("Source New Balance: %s%n", MoneyUtils.format(activeAccount.getBalance()));
        } catch (InvalidPINException | AccountLockedException ex) {
            out.println("[SECURITY DECLINED] " + ex.getMessage());
        } catch (AccountNotFoundException | InsufficientFundsException | InvalidAmountException ex) {
            out.println("[TRANSFER DECLINED] " + ex.getMessage());
        }
    }

    private void handleInterestCalculation(Account activeAccount) {
        if (!requireActiveAccount(activeAccount)) {
            return;
        }
        out.printf("Account: %s (%s) | Balance: %s | Annual Rate: %s%n",
                activeAccount.getAccountNumber(),
                activeAccount.getAccountType(),
                MoneyUtils.format(activeAccount.getBalance()),
                MoneyUtils.formatPercent(activeAccount.getAnnualInterestRate()));

        String monthsInput = readLine("Months to compute [default 1]: ");
        int months = 1;
        if (!monthsInput.isEmpty()) {
            try {
                months = Integer.parseInt(monthsInput);
            } catch (NumberFormatException ex) {
                out.println("[ERROR] Invalid number of months.");
                return;
            }
        }

        try {
            BigDecimal projected = activeAccount.calculateInterest(months);
            out.printf("Projected Interest for %d month(s): %s%n",
                    months, MoneyUtils.format(projected));

            if (projected.compareTo(BigDecimal.ZERO) > 0) {
                String apply = readLine("Credit this interest to account balance now? (y/n): ");
                if ("y".equalsIgnoreCase(apply) || "yes".equalsIgnoreCase(apply)) {
                    BigDecimal credited = activeAccount.applyInterest(months);
                    out.printf("[SUCCESS] Credited %s interest. New Balance: %s%n",
                            MoneyUtils.format(credited),
                            MoneyUtils.format(activeAccount.getBalance()));
                }
            } else {
                out.println("No interest accrued (balance must be positive).");
            }
        } catch (InvalidAmountException ex) {
            out.println("[ERROR] " + ex.getMessage());
        }
    }

    private void handleViewAuditTrail(Customer customer, Account activeAccount) {
        if (customer.getAccounts().isEmpty()) {
            out.println("No accounts available.");
            return;
        }
        out.println("1. Active Account Only (" + (activeAccount != null ? activeAccount.getAccountNumber() : "None") + ")");
        out.println("2. All Accounts Owned by " + customer.getCustomerId());
        String scope = readLine("Select audit scope [1-2, default 1]: ");

        if ("2".equals(scope)) {
            for (Account account : customer.getAccounts()) {
                printAccountLogs(account);
            }
        } else if (activeAccount != null) {
            printAccountLogs(activeAccount);
        }
    }

    private void printAccountLogs(Account account) {
        out.println("\n--- AUDIT TRAIL: " + account.getAccountNumber() + " (" + account.getAccountType() + ") ---");
        out.println(String.format("%-10s | %-19s | %-20s | %-7s | %12s | %13s | %s",
                "TXN ID", "Timestamp", "Type", "Status", "Amount", "Resulting Bal", "Description"));
        out.println(SUB_DIVIDER);
        List<TransactionLog> logs = account.getTransactionLogs();
        if (logs.isEmpty()) {
            out.println("No transaction records.");
            return;
        }
        for (TransactionLog log : logs) {
            out.println(log.toFormattedRow());
        }
        out.println(SUB_DIVIDER);
    }

    private Account promptOpenAccountFor(Customer customer) {
        out.println("\n--- OPEN BANK ACCOUNT ---");
        out.println("1. Checking Account (0.50% APY, $500.00 Overdraft Protection)");
        out.println("2. Savings Account  (4.50% APY, $100.00 Minimum Balance)");
        String type = readLine("Select account type [1-2]: ");

        if (!"1".equals(type) && !"2".equals(type)) {
            out.println("Account creation cancelled.");
            return null;
        }

        BigDecimal openingDeposit = readMoneyAmount("Enter opening deposit amount ($): ");
        try {
            if ("1".equals(type)) {
                String customOd = readLine("Overdraft limit [$500.00 default, press Enter for default]: ");
                if (customOd.isEmpty()) {
                    return bank.openCheckingAccount(customer, openingDeposit);
                }
                BigDecimal odLimit = parseMoney(customOd);
                return bank.openCheckingAccount(customer, openingDeposit, odLimit);
            } else {
                String customMin = readLine("Minimum balance [$100.00 default, press Enter for default]: ");
                if (customMin.isEmpty()) {
                    return bank.openSavingsAccount(customer, openingDeposit);
                }
                BigDecimal minBal = parseMoney(customMin);
                return bank.openSavingsAccount(customer, openingDeposit, minBal);
            }
        } catch (InvalidAmountException | IllegalArgumentException ex) {
            out.println("[ERROR] Could not open account: " + ex.getMessage());
            return null;
        }
    }

    private void handleChangePin(Customer customer) {
        out.println("\n--- CHANGE SECURITY PIN ---");
        String currentPin = readNonBlankLine("Enter current PIN: ");
        String newPin = readNonBlankLine("Enter new 4-6 digit numeric PIN: ");
        try {
            customer.changePin(currentPin, newPin);
            out.println("[SUCCESS] PIN updated and logged in your audit trail.");
        } catch (InvalidPINException | AccountLockedException ex) {
            out.println("[SECURITY ERROR] " + ex.getMessage());
        }
    }

    private boolean requireActiveAccount(Account activeAccount) {
        if (activeAccount == null) {
            out.println("[INFO] No active account selected. Open an account first via option 8.");
            return false;
        }
        return true;
    }

    private String readLine(String prompt) {
        out.print(prompt);
        out.flush();
        if (!scanner.hasNextLine()) {
            throw new EndOfInputException();
        }
        return scanner.nextLine().trim();
    }

    private String readNonBlankLine(String prompt) {
        while (true) {
            String line = readLine(prompt);
            if (!line.isEmpty()) {
                return line;
            }
            out.println("Input cannot be empty. Please try again.");
        }
    }

    private BigDecimal readMoneyAmount(String prompt) {
        while (true) {
            String raw = readNonBlankLine(prompt);
            try {
                return parseMoney(raw);
            } catch (IllegalArgumentException ex) {
                out.println("Invalid monetary amount. Example formats: 250 or 250.75");
            }
        }
    }

    private static BigDecimal parseMoney(String raw) {
        String cleaned = raw.replace("$", "").replace(",", "").trim();
        BigDecimal value = new BigDecimal(cleaned);
        return MoneyUtils.scale(value);
    }
}
