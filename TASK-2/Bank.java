import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Core banking registry and service coordinator managing customers, checking/savings accounts,
 * authentication, atomic inter-account transfers, and batch interest processing.
 */
public class Bank {

    private final String bankName;
    private final Map<String, Customer> customers;
    private final Map<String, Account> accounts;

    private final AtomicInteger customerSeq = new AtomicInteger(1001);
    private final AtomicInteger checkingSeq = new AtomicInteger(1001);
    private final AtomicInteger savingsSeq = new AtomicInteger(1001);

    /**
     * Creates an empty bank instance with the given name.
     *
     * @param bankName display name of the bank
     */
    public Bank(String bankName) {
        if (bankName == null || bankName.isBlank()) {
            throw new IllegalArgumentException("Bank name cannot be blank.");
        }
        this.bankName = bankName.trim();
        this.customers = new LinkedHashMap<>();
        this.accounts = new LinkedHashMap<>();
    }

    /**
     * Creates a bank pre-populated with realistic sample customers and accounts for interactive demos.
     *
     * @return seeded Bank instance
     */
    public static Bank createWithDemoData() {
        Bank bank = new Bank("Datheon Core Bank");
        try {
            Customer aarav = bank.registerCustomer(
                    "CUST-1001", "Aarav Sharma", "aarav.sharma@example.com", "+91-9876543210", "1234");
            bank.openCheckingAccount(
                    "CHK-1001",
                    aarav,
                    new BigDecimal("1500.00"),
                    CheckingAccount.DEFAULT_INTEREST_RATE,
                    new BigDecimal("500.00"));
            bank.openSavingsAccount(
                    "SAV-1001",
                    aarav,
                    new BigDecimal("5000.00"),
                    SavingsAccount.DEFAULT_INTEREST_RATE,
                    new BigDecimal("100.00"));

            Customer priya = bank.registerCustomer(
                    "CUST-1002", "Priya Nair", "priya.nair@example.com", "+91-9123456780", "4321");
            bank.openCheckingAccount(
                    "CHK-2001",
                    priya,
                    new BigDecimal("750.00"),
                    CheckingAccount.DEFAULT_INTEREST_RATE,
                    new BigDecimal("300.00"));
            bank.openSavingsAccount(
                    "SAV-2001",
                    priya,
                    new BigDecimal("2500.00"),
                    SavingsAccount.DEFAULT_INTEREST_RATE,
                    new BigDecimal("200.00"));

            // Advance sequence generators past seeded numbers so new registrations never collide.
            bank.customerSeq.set(1003);
            bank.checkingSeq.set(2002);
            bank.savingsSeq.set(2002);
        } catch (BankingException ex) {
            throw new IllegalStateException("Failed to seed demo banking data.", ex);
        }
        return bank;
    }

    /**
     * Registers a new customer with an auto-generated customer ID (e.g., CUST-1001).
     *
     * @param fullName customer full name
     * @param email contact email
     * @param phone contact phone
     * @param rawPin initial 4-to-6 digit PIN
     * @return created Customer
     * @throws InvalidPINException if PIN format is invalid
     */
    public Customer registerCustomer(String fullName, String email, String phone, String rawPin)
            throws InvalidPINException {
        String id = nextUniqueId("CUST-", customerSeq, customers);
        return registerCustomer(id, fullName, email, phone, rawPin);
    }

    /**
     * Registers a new customer with an explicit customer ID.
     *
     * @param customerId unique customer ID
     * @param fullName customer full name
     * @param email contact email
     * @param phone contact phone
     * @param rawPin initial 4-to-6 digit PIN
     * @return created Customer
     * @throws InvalidPINException if PIN format is invalid
     */
    public Customer registerCustomer(
            String customerId,
            String fullName,
            String email,
            String phone,
            String rawPin) throws InvalidPINException {
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("Customer ID cannot be blank.");
        }
        String key = customerId.trim().toUpperCase();
        if (customers.containsKey(key)) {
            throw new IllegalArgumentException("Customer ID already exists: " + key);
        }
        Customer customer = new Customer(key, fullName, email, phone, rawPin);
        customers.put(key, customer);
        return customer;
    }

    /**
     * Opens a CheckingAccount with default interest rate and overdraft limit.
     *
     * @param owner account owner
     * @param initialBalance opening deposit
     * @return newly opened CheckingAccount
     * @throws InvalidAmountException if opening balance is negative
     */
    public CheckingAccount openCheckingAccount(Customer owner, BigDecimal initialBalance)
            throws InvalidAmountException {
        return openCheckingAccount(owner, initialBalance, CheckingAccount.DEFAULT_OVERDRAFT_LIMIT);
    }

    /**
     * Opens a CheckingAccount with an auto-generated account number and custom overdraft limit.
     *
     * @param owner account owner
     * @param initialBalance opening deposit
     * @param overdraftLimit overdraft limit (&gt;= 0)
     * @return newly opened CheckingAccount
     * @throws InvalidAmountException if opening balance or overdraft limit is negative
     */
    public CheckingAccount openCheckingAccount(
            Customer owner,
            BigDecimal initialBalance,
            BigDecimal overdraftLimit) throws InvalidAmountException {
        return openCheckingAccount(
                nextUniqueId("CHK-", checkingSeq, accounts),
                owner,
                initialBalance,
                CheckingAccount.DEFAULT_INTEREST_RATE,
                overdraftLimit);
    }

    /**
     * Opens a CheckingAccount with explicit parameters.
     *
     * @param accountNumber unique account number
     * @param owner registered owner
     * @param initialBalance opening balance
     * @param annualInterestRate annual rate (e.g., 0.005)
     * @param overdraftLimit overdraft limit (&gt;= 0)
     * @return newly opened CheckingAccount
     * @throws InvalidAmountException if any monetary value or rate is negative
     */
    public CheckingAccount openCheckingAccount(
            String accountNumber,
            Customer owner,
            BigDecimal initialBalance,
            BigDecimal annualInterestRate,
            BigDecimal overdraftLimit) throws InvalidAmountException {
        validateOwnerRegistered(owner);
        String key = validateNewAccountNumber(accountNumber);
        CheckingAccount account = new CheckingAccount(
                key, owner, initialBalance, annualInterestRate, overdraftLimit);
        accounts.put(key, account);
        return account;
    }

    /**
     * Opens a SavingsAccount with default interest rate and minimum balance.
     *
     * @param owner account owner
     * @param initialBalance opening balance
     * @return newly opened SavingsAccount
     * @throws InvalidAmountException if balance violates minimum balance rules
     */
    public SavingsAccount openSavingsAccount(Customer owner, BigDecimal initialBalance)
            throws InvalidAmountException {
        return openSavingsAccount(owner, initialBalance, SavingsAccount.DEFAULT_MINIMUM_BALANCE);
    }

    /**
     * Opens a SavingsAccount with an auto-generated account number and custom minimum balance.
     *
     * @param owner account owner
     * @param initialBalance opening balance
     * @param minimumBalance required minimum balance (&gt;= 0)
     * @return newly opened SavingsAccount
     * @throws InvalidAmountException if balance or minimum balance violates constraints
     */
    public SavingsAccount openSavingsAccount(
            Customer owner,
            BigDecimal initialBalance,
            BigDecimal minimumBalance) throws InvalidAmountException {
        return openSavingsAccount(
                nextUniqueId("SAV-", savingsSeq, accounts),
                owner,
                initialBalance,
                SavingsAccount.DEFAULT_INTEREST_RATE,
                minimumBalance);
    }

    /**
     * Opens a SavingsAccount with explicit parameters.
     *
     * @param accountNumber unique account number
     * @param owner registered owner
     * @param initialBalance opening balance
     * @param annualInterestRate annual rate (e.g., 0.045)
     * @param minimumBalance required minimum balance (&gt;= 0)
     * @return newly opened SavingsAccount
     * @throws InvalidAmountException if any amount violates constraints
     */
    public SavingsAccount openSavingsAccount(
            String accountNumber,
            Customer owner,
            BigDecimal initialBalance,
            BigDecimal annualInterestRate,
            BigDecimal minimumBalance) throws InvalidAmountException {
        validateOwnerRegistered(owner);
        String key = validateNewAccountNumber(accountNumber);
        SavingsAccount account = new SavingsAccount(
                key, owner, initialBalance, annualInterestRate, minimumBalance);
        accounts.put(key, account);
        return account;
    }

    /**
     * Authenticates a customer using either their Customer ID or one of their Account Numbers plus PIN.
     *
     * @param customerOrAccountId customer ID (e.g. CUST-1001) or account number (e.g. CHK-1001)
     * @param pin raw numeric PIN
     * @return authenticated Customer
     * @throws AccountNotFoundException if no matching customer or account exists
     * @throws AccountLockedException if the customer profile is security-locked
     * @throws InvalidPINException if the PIN is incorrect
     */
    public Customer authenticate(String customerOrAccountId, String pin)
            throws AccountNotFoundException, AccountLockedException, InvalidPINException {
        Customer customer = resolveCustomerByIdentifier(customerOrAccountId);
        customer.verifyPin(pin);
        return customer;
    }

    /**
     * Resolves a customer from either a customer ID or an owned account number.
     *
     * @param identifier customer ID or account number
     * @return resolved Customer
     * @throws AccountNotFoundException if no match exists
     */
    public Customer resolveCustomerByIdentifier(String identifier) throws AccountNotFoundException {
        if (identifier == null || identifier.isBlank()) {
            throw new AccountNotFoundException(String.valueOf(identifier));
        }
        String key = identifier.trim().toUpperCase();
        Customer direct = customers.get(key);
        if (direct != null) {
            return direct;
        }
        Account account = accounts.get(key);
        if (account != null) {
            return account.getOwner();
        }
        throw new AccountNotFoundException(identifier);
    }

    /**
     * Looks up a registered customer by customer ID.
     *
     * @param customerId customer ID
     * @return Customer instance
     * @throws AccountNotFoundException if not found
     */
    public Customer findCustomer(String customerId) throws AccountNotFoundException {
        if (customerId == null || customerId.isBlank()) {
            throw new AccountNotFoundException(String.valueOf(customerId));
        }
        Customer found = customers.get(customerId.trim().toUpperCase());
        if (found == null) {
            throw new AccountNotFoundException(customerId);
        }
        return found;
    }

    /**
     * Looks up an account by account number.
     *
     * @param accountNumber account number
     * @return Account instance
     * @throws AccountNotFoundException if not found
     */
    public Account findAccount(String accountNumber) throws AccountNotFoundException {
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new AccountNotFoundException(String.valueOf(accountNumber));
        }
        Account found = accounts.get(accountNumber.trim().toUpperCase());
        if (found == null) {
            throw new AccountNotFoundException(accountNumber);
        }
        return found;
    }

    /**
     * Executes a PIN-authorized atomic funds transfer between two accounts.
     *
     * @param sourceAccountNumber originating account number
     * @param destinationAccountNumber recipient account number
     * @param amount positive transfer amount
     * @param authorizingPin PIN of the source account's owner
     * @throws AccountNotFoundException if either account does not exist
     * @throws AccountLockedException if the source customer profile is locked
     * @throws InvalidPINException if PIN verification fails
     * @throws InvalidAmountException if amount &lt;= 0 or source equals destination
     * @throws InsufficientFundsException if source lacks sufficient funds/overdraft
     */
    public void transfer(
            String sourceAccountNumber,
            String destinationAccountNumber,
            BigDecimal amount,
            String authorizingPin)
            throws AccountNotFoundException, AccountLockedException, InvalidPINException,
            InvalidAmountException, InsufficientFundsException {
        Account source = findAccount(sourceAccountNumber);
        Account destination = findAccount(destinationAccountNumber);
        if (source == destination) {
            throw new InvalidAmountException("Source and destination accounts must be different.");
        }
        source.getOwner().verifyPin(authorizingPin);
        executeTransfer(source, destination, amount);
    }

    /**
     * Executes an atomic funds transfer between two accounts (for pre-authenticated callers).
     *
     * @param sourceAccountNumber originating account number
     * @param destinationAccountNumber recipient account number
     * @param amount positive transfer amount
     * @throws AccountNotFoundException if either account does not exist
     * @throws AccountLockedException if source customer profile is locked
     * @throws InvalidAmountException if amount &lt;= 0 or source equals destination
     * @throws InsufficientFundsException if source lacks sufficient funds/overdraft
     */
    public void transfer(
            String sourceAccountNumber,
            String destinationAccountNumber,
            BigDecimal amount)
            throws AccountNotFoundException, AccountLockedException,
            InvalidAmountException, InsufficientFundsException {
        Account source = findAccount(sourceAccountNumber);
        Account destination = findAccount(destinationAccountNumber);
        if (source == destination) {
            throw new InvalidAmountException("Source and destination accounts must be different.");
        }
        executeTransfer(source, destination, amount);
    }

    private void executeTransfer(Account source, Account destination, BigDecimal amount)
            throws InsufficientFundsException, InvalidAmountException, AccountLockedException {
        source.debitForTransfer(amount, destination.getAccountNumber());
        try {
            destination.creditForTransfer(amount, source.getAccountNumber());
        } catch (RuntimeException | InvalidAmountException ex) {
            // Rollback source balance if unexpected failure occurred on credit
            source.creditForTransfer(amount, destination.getAccountNumber() + " [ROLLBACK]");
            throw ex;
        }
    }

    /**
     * Applies 1 month of interest polymorphically across all registered accounts.
     *
     * @return map of account number to credited interest amount
     */
    public Map<String, BigDecimal> applyMonthlyInterestToAllAccounts() {
        Map<String, BigDecimal> results = new LinkedHashMap<>();
        for (Account account : accounts.values()) {
            BigDecimal credited = account.applyInterest();
            results.put(account.getAccountNumber(), credited);
        }
        return results;
    }

    private void validateOwnerRegistered(Customer owner) {
        Objects.requireNonNull(owner, "Account owner cannot be null.");
        if (!customers.containsKey(owner.getCustomerId().toUpperCase())) {
            throw new IllegalArgumentException(
                    "Owner must be registered with the bank first: " + owner.getCustomerId());
        }
    }

    private String validateNewAccountNumber(String accountNumber) {
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new IllegalArgumentException("Account number cannot be blank.");
        }
        String key = accountNumber.trim().toUpperCase();
        if (accounts.containsKey(key)) {
            throw new IllegalArgumentException("Account number already exists: " + key);
        }
        return key;
    }

    private static <T> String nextUniqueId(String prefix, AtomicInteger seq, Map<String, T> registry) {
        String candidate;
        do {
            candidate = prefix + seq.getAndIncrement();
        } while (registry.containsKey(candidate));
        return candidate;
    }

    public String getBankName() {
        return bankName;
    }

    public Collection<Customer> getAllCustomers() {
        return Collections.unmodifiableCollection(customers.values());
    }

    public Collection<Account> getAllAccounts() {
        return Collections.unmodifiableCollection(accounts.values());
    }
}
