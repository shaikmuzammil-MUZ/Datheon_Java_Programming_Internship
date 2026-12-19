import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Abstract base class representing a customer bank account.
 * Encapsulates balance integrity, immutable audit logging, PIN-guarded withdrawals,
 * transfers, and polymorphic interest computation.
 */
public abstract class Account implements InterestBearing {

    private static final AtomicLong TXN_SEQUENCE = new AtomicLong(1);

    private final String accountNumber;
    private final Customer owner;
    private final LocalDateTime openedAt;
    private final BigDecimal annualInterestRate;
    private final List<TransactionLog> transactionLogs;

    private BigDecimal balance;

    /**
     * Initializes common account state and records the initial opening audit entry.
     *
     * @param accountNumber unique account identifier
     * @param owner owning Customer instance
     * @param initialBalance opening balance (&gt;= 0)
     * @param annualInterestRate annual interest rate as decimal fraction (&gt;= 0)
     * @throws InvalidAmountException if initialBalance or annualInterestRate is negative
     */
    protected Account(
            String accountNumber,
            Customer owner,
            BigDecimal initialBalance,
            BigDecimal annualInterestRate) throws InvalidAmountException {
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new IllegalArgumentException("Account number cannot be blank.");
        }
        this.owner = Objects.requireNonNull(owner, "Account owner cannot be null.");
        this.accountNumber = accountNumber.trim().toUpperCase();
        this.balance = MoneyUtils.requireNonNegative(initialBalance, "Initial balance");
        if (annualInterestRate == null || annualInterestRate.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidAmountException("Annual interest rate cannot be negative.");
        }
        this.annualInterestRate = annualInterestRate;
        this.openedAt = LocalDateTime.now();
        this.transactionLogs = new ArrayList<>();

        recordLog(
                TransactionType.ACCOUNT_OPENED,
                TransactionStatus.SUCCESS,
                this.balance,
                getAccountType() + " opened with initial deposit of " + MoneyUtils.format(this.balance));
        this.owner.attachAccount(this);
    }

    /**
     * Returns the human-readable account product name (e.g., "Checking", "Savings").
     *
     * @return account type label
     */
    public abstract String getAccountType();

    /**
     * Returns the maximum amount currently available to withdraw, accounting for
     * account-specific constraints such as minimum balance or overdraft limit.
     *
     * @return available withdrawable funds (&gt;= $0.00)
     */
    public abstract BigDecimal getAvailableFunds();

    /**
     * Computes 1 month of simple monthly interest for the supplied balance snapshot.
     * Positive balances accrue {@code principal * annualInterestRate / 12}; zero or
     * negative (overdrawn) balances accrue {@code $0.00}.
     *
     * @param principal simulated or current account balance
     * @return monthly interest earned (never negative)
     */
    protected BigDecimal calculateSingleMonthInterest(BigDecimal principal) {
        if (principal == null || principal.compareTo(BigDecimal.ZERO) <= 0) {
            return MoneyUtils.scale(BigDecimal.ZERO);
        }
        BigDecimal monthlyInterest = principal
                .multiply(annualInterestRate)
                .divide(MoneyUtils.MONTHS_IN_YEAR, MoneyUtils.CURRENCY_SCALE, MoneyUtils.CURRENCY_ROUNDING);
        return MoneyUtils.scale(monthlyInterest);
    }

    /**
     * Hook allowing subclasses to classify a withdrawal (e.g., OVERDRAFT_WITHDRAWAL)
     * and provide account-specific audit context.
     *
     * @param amount withdrawn amount
     * @param resultingBalance balance after debit
     * @return TransactionType to record
     */
    protected TransactionType resolveWithdrawalType(BigDecimal amount, BigDecimal resultingBalance) {
        return TransactionType.WITHDRAWAL;
    }

    /**
     * Hook allowing subclasses to customize withdrawal audit descriptions.
     *
     * @param amount withdrawn amount
     * @param resultingBalance balance after debit
     * @return audit description
     */
    protected String buildWithdrawalDescription(BigDecimal amount, BigDecimal resultingBalance) {
        return "Withdrawal of " + MoneyUtils.format(amount);
    }

    /**
     * Hook allowing subclasses to provide policy context when a withdrawal is declined.
     *
     * @return policy note (for example, minimum balance or overdraft limit details)
     */
    protected String getWithdrawalPolicyNote() {
        return "";
    }

    /**
     * Deposits a positive monetary amount into this account.
     *
     * @param amount amount to deposit
     * @throws InvalidAmountException if amount is null or &lt;= 0
     */
    public void deposit(BigDecimal amount) throws InvalidAmountException {
        applyCredit(amount, TransactionType.DEPOSIT, "Cash/electronic deposit");
    }

    /**
     * Convenience overload to deposit a double amount.
     *
     * @param amount amount to deposit
     * @throws InvalidAmountException if amount is &lt;= 0
     */
    public final void deposit(double amount) throws InvalidAmountException {
        deposit(MoneyUtils.of(amount));
    }

    /**
     * Withdraws funds from this account subject to security lock and subclass withdrawal rules.
     *
     * @param amount amount to withdraw
     * @throws InsufficientFundsException if amount exceeds {@link #getAvailableFunds()}
     * @throws InvalidAmountException if amount is null or &lt;= 0
     * @throws AccountLockedException if the owning customer profile is security-locked
     */
    public void withdraw(BigDecimal amount)
            throws InsufficientFundsException, InvalidAmountException, AccountLockedException {
        applyDebit(amount, false, null);
    }

    /**
     * Convenience overload to withdraw a double amount.
     *
     * @param amount amount to withdraw
     * @throws InsufficientFundsException if amount exceeds available funds
     * @throws InvalidAmountException if amount is &lt;= 0
     * @throws AccountLockedException if the owning customer profile is security-locked
     */
    public final void withdraw(double amount)
            throws InsufficientFundsException, InvalidAmountException, AccountLockedException {
        withdraw(MoneyUtils.of(amount));
    }

    /**
     * Verifies the customer's PIN before performing a secure withdrawal.
     *
     * @param amount amount to withdraw
     * @param pin customer PIN for authorization
     * @throws AccountLockedException if the customer profile is locked
     * @throws InvalidPINException if PIN verification fails
     * @throws InvalidAmountException if amount is &lt;= 0
     * @throws InsufficientFundsException if funds are insufficient
     */
    public final void withdraw(BigDecimal amount, String pin)
            throws AccountLockedException, InvalidPINException, InvalidAmountException, InsufficientFundsException {
        owner.verifyPin(pin);
        withdraw(amount);
    }

    /**
     * Convenience overload for PIN-verified withdrawal using a double amount.
     *
     * @param amount amount to withdraw
     * @param pin customer PIN
     * @throws AccountLockedException if the customer profile is locked
     * @throws InvalidPINException if PIN verification fails
     * @throws InvalidAmountException if amount is &lt;= 0
     * @throws InsufficientFundsException if funds are insufficient
     */
    public final void withdraw(double amount, String pin)
            throws AccountLockedException, InvalidPINException, InvalidAmountException, InsufficientFundsException {
        withdraw(MoneyUtils.of(amount), pin);
    }

    /**
     * Verifies the supplied PIN against this account's owner.
     *
     * @param pin candidate PIN
     * @throws AccountLockedException if locked
     * @throws InvalidPINException if PIN does not match
     */
    public void verifyPin(String pin) throws AccountLockedException, InvalidPINException {
        owner.verifyPin(pin);
    }

    /**
     * Executes an outgoing transfer debit on this account.
     *
     * @param amount transfer amount
     * @param destinationAccountNumber target account number for audit trail
     * @throws InsufficientFundsException if available funds are exceeded
     * @throws InvalidAmountException if amount is invalid
     * @throws AccountLockedException if customer profile is locked
     */
    void debitForTransfer(BigDecimal amount, String destinationAccountNumber)
            throws InsufficientFundsException, InvalidAmountException, AccountLockedException {
        applyDebit(amount, true, destinationAccountNumber);
    }

    /**
     * Executes an incoming transfer credit on this account.
     *
     * @param amount transfer amount
     * @param sourceAccountNumber originating account number for audit trail
     * @throws InvalidAmountException if amount is invalid
     */
    void creditForTransfer(BigDecimal amount, String sourceAccountNumber) throws InvalidAmountException {
        applyCredit(amount, TransactionType.TRANSFER_IN, "Transfer received from " + sourceAccountNumber);
    }

    private void applyCredit(BigDecimal rawAmount, TransactionType type, String description)
            throws InvalidAmountException {
        BigDecimal validAmount;
        try {
            validAmount = MoneyUtils.requirePositive(rawAmount, type.getLabel());
        } catch (InvalidAmountException ex) {
            recordLog(
                    TransactionType.FAILED_DEPOSIT,
                    TransactionStatus.FAILED,
                    rawAmount == null ? BigDecimal.ZERO : rawAmount,
                    "Declined: " + ex.getMessage());
            throw ex;
        }

        balance = MoneyUtils.scale(balance.add(validAmount));
        recordLog(type, TransactionStatus.SUCCESS, validAmount, description);
    }

    private void applyDebit(BigDecimal rawAmount, boolean isTransfer, String counterpartyAccount)
            throws InsufficientFundsException, InvalidAmountException, AccountLockedException {
        if (owner.isLocked()) {
            recordLog(
                    TransactionType.FAILED_WITHDRAWAL,
                    TransactionStatus.FAILED,
                    rawAmount == null ? BigDecimal.ZERO : rawAmount,
                    "Declined: Customer profile " + owner.getCustomerId() + " is locked.");
            throw new AccountLockedException(owner.getCustomerId());
        }

        BigDecimal validAmount;
        try {
            validAmount = MoneyUtils.requirePositive(rawAmount, isTransfer ? "Transfer" : "Withdrawal");
        } catch (InvalidAmountException ex) {
            recordLog(
                    TransactionType.FAILED_WITHDRAWAL,
                    TransactionStatus.FAILED,
                    rawAmount == null ? BigDecimal.ZERO : rawAmount,
                    "Declined: " + ex.getMessage());
            throw ex;
        }

        BigDecimal available = getAvailableFunds();
        if (validAmount.compareTo(available) > 0) {
            String note = getWithdrawalPolicyNote();
            String suffix = note.isEmpty() ? "" : " (" + note + ")";
            recordLog(
                    TransactionType.FAILED_WITHDRAWAL,
                    TransactionStatus.FAILED,
                    validAmount,
                    String.format("Declined: Requested %s exceeds available %s%s",
                            MoneyUtils.format(validAmount),
                            MoneyUtils.format(available),
                            suffix));
            throw new InsufficientFundsException(
                    String.format("Insufficient funds in %s (%s): requested %s, available %s%s.",
                            accountNumber,
                            getAccountType(),
                            MoneyUtils.format(validAmount),
                            MoneyUtils.format(available),
                            suffix),
                    accountNumber,
                    validAmount,
                    available);
        }

        BigDecimal newBalance = MoneyUtils.scale(balance.subtract(validAmount));
        balance = newBalance;

        if (isTransfer) {
            String overdraftFlag = newBalance.compareTo(BigDecimal.ZERO) < 0 ? " [Overdraft utilized]" : "";
            recordLog(
                    TransactionType.TRANSFER_OUT,
                    TransactionStatus.SUCCESS,
                    validAmount,
                    "Transfer to " + counterpartyAccount + overdraftFlag);
        } else {
            TransactionType txType = resolveWithdrawalType(validAmount, newBalance);
            String desc = buildWithdrawalDescription(validAmount, newBalance);
            recordLog(txType, TransactionStatus.SUCCESS, validAmount, desc);
        }
    }

    @Override
    public BigDecimal calculateInterest() {
        return calculateSingleMonthInterest(balance);
    }

    @Override
    public BigDecimal calculateInterest(int months) throws InvalidAmountException {
        if (months <= 0) {
            throw new InvalidAmountException("Interest period in months must be at least 1.");
        }
        BigDecimal simulatedBalance = balance;
        BigDecimal totalInterest = BigDecimal.ZERO;
        for (int i = 0; i < months; i++) {
            BigDecimal monthlyInterest = calculateSingleMonthInterest(simulatedBalance);
            totalInterest = totalInterest.add(monthlyInterest);
            simulatedBalance = simulatedBalance.add(monthlyInterest);
        }
        return MoneyUtils.scale(totalInterest);
    }

    @Override
    public BigDecimal applyInterest() {
        try {
            return applyInterest(1);
        } catch (InvalidAmountException ex) {
            throw new IllegalStateException("Unexpected invalid constant period.", ex);
        }
    }

    @Override
    public BigDecimal applyInterest(int months) throws InvalidAmountException {
        BigDecimal accrued = calculateInterest(months);
        if (accrued.compareTo(BigDecimal.ZERO) > 0) {
            balance = MoneyUtils.scale(balance.add(accrued));
            recordLog(
                    TransactionType.INTEREST_CREDITED,
                    TransactionStatus.SUCCESS,
                    accrued,
                    String.format("Interest credited for %d month(s) at %s APY",
                            months,
                            MoneyUtils.formatPercent(annualInterestRate)));
        }
        return accrued;
    }

    /**
     * Records a non-monetary security event (PIN failure, PIN change, lock/unlock) on this account's audit trail.
     *
     * @param type security transaction type
     * @param status outcome status
     * @param description contextual explanation
     */
    void recordSecurityEvent(TransactionType type, TransactionStatus status, String description) {
        recordLog(type, status, BigDecimal.ZERO, description);
    }

    private void recordLog(
            TransactionType type,
            TransactionStatus status,
            BigDecimal amount,
            String description) {
        String txnId = String.format("TXN-%06d", TXN_SEQUENCE.getAndIncrement());
        transactionLogs.add(new TransactionLog(
                txnId,
                LocalDateTime.now(),
                accountNumber,
                type,
                status,
                amount,
                balance,
                description));
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public Customer getOwner() {
        return owner;
    }

    public LocalDateTime getOpenedAt() {
        return openedAt;
    }

    public BigDecimal getBalance() {
        return MoneyUtils.scale(balance);
    }

    @Override
    public BigDecimal getAnnualInterestRate() {
        return annualInterestRate;
    }

    public List<TransactionLog> getTransactionLogs() {
        return Collections.unmodifiableList(transactionLogs);
    }

    /**
     * Returns a concise polymorphic summary row describing this account's current status.
     *
     * @return formatted summary string
     */
    public String getAccountSummary() {
        return String.format("%-10s | %-8s | Balance: %12s | Available: %12s | Rate: %6s",
                accountNumber,
                getAccountType(),
                MoneyUtils.format(getBalance()),
                MoneyUtils.format(getAvailableFunds()),
                MoneyUtils.formatPercent(getAnnualInterestRate()));
    }

    @Override
    public String toString() {
        return getAccountSummary();
    }
}
