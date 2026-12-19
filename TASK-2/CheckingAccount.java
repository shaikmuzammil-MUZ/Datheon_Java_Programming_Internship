import java.math.BigDecimal;

/**
 * Checking account supporting overdraft protection up to a configured {@code overdraftLimit}
 * and interest calculation on positive balances.
 */
public class CheckingAccount extends Account {

    public static final BigDecimal DEFAULT_INTEREST_RATE = new BigDecimal("0.005");
    public static final BigDecimal DEFAULT_OVERDRAFT_LIMIT = new BigDecimal("500.00");

    private final BigDecimal overdraftLimit;

    /**
     * Creates a checking account with default interest rate (0.50% APY) and overdraft limit ($500.00).
     *
     * @param accountNumber unique account number
     * @param owner owning customer
     * @param initialBalance opening balance (&gt;= 0)
     * @throws InvalidAmountException if initialBalance is negative
     */
    public CheckingAccount(String accountNumber, Customer owner, BigDecimal initialBalance)
            throws InvalidAmountException {
        this(accountNumber, owner, initialBalance, DEFAULT_INTEREST_RATE, DEFAULT_OVERDRAFT_LIMIT);
    }

    /**
     * Creates a checking account with custom interest rate and overdraft limit.
     *
     * @param accountNumber unique account number
     * @param owner owning customer
     * @param initialBalance opening balance (&gt;= 0)
     * @param annualInterestRate annual interest rate as decimal (e.g., 0.005 for 0.5%)
     * @param overdraftLimit maximum allowed negative balance magnitude (&gt;= 0)
     * @throws InvalidAmountException if initialBalance, interest rate, or overdraft limit is negative
     */
    public CheckingAccount(
            String accountNumber,
            Customer owner,
            BigDecimal initialBalance,
            BigDecimal annualInterestRate,
            BigDecimal overdraftLimit) throws InvalidAmountException {
        super(accountNumber, owner, initialBalance, annualInterestRate);
        this.overdraftLimit = MoneyUtils.requireNonNegative(overdraftLimit, "Overdraft limit");
    }

    @Override
    public String getAccountType() {
        return "Checking";
    }

    @Override
    public BigDecimal getAvailableFunds() {
        BigDecimal totalAvailable = getBalance().add(overdraftLimit);
        return totalAvailable.compareTo(BigDecimal.ZERO) > 0
                ? MoneyUtils.scale(totalAvailable)
                : MoneyUtils.scale(BigDecimal.ZERO);
    }

    /**
     * Returns how much of the overdraft facility is currently utilized (&gt;= $0.00).
     *
     * @return current overdraft balance used
     */
    public BigDecimal getOverdraftUsed() {
        BigDecimal current = getBalance();
        if (current.compareTo(BigDecimal.ZERO) >= 0) {
            return MoneyUtils.scale(BigDecimal.ZERO);
        }
        return MoneyUtils.scale(current.abs());
    }

    @Override
    protected TransactionType resolveWithdrawalType(BigDecimal amount, BigDecimal resultingBalance) {
        if (resultingBalance.compareTo(BigDecimal.ZERO) < 0) {
            return TransactionType.OVERDRAFT_WITHDRAWAL;
        }
        return TransactionType.WITHDRAWAL;
    }

    @Override
    protected String buildWithdrawalDescription(BigDecimal amount, BigDecimal resultingBalance) {
        if (resultingBalance.compareTo(BigDecimal.ZERO) < 0) {
            return String.format("Withdrawal of %s (Overdraft used: %s / %s)",
                    MoneyUtils.format(amount),
                    MoneyUtils.format(resultingBalance.abs()),
                    MoneyUtils.format(overdraftLimit));
        }
        return super.buildWithdrawalDescription(amount, resultingBalance);
    }

    @Override
    protected String getWithdrawalPolicyNote() {
        return "Overdraft limit: " + MoneyUtils.format(overdraftLimit);
    }

    public BigDecimal getOverdraftLimit() {
        return overdraftLimit;
    }

    @Override
    public String getAccountSummary() {
        String base = super.getAccountSummary() + " | Overdraft: " + MoneyUtils.format(overdraftLimit);
        BigDecimal used = getOverdraftUsed();
        if (used.compareTo(BigDecimal.ZERO) > 0) {
            return base + " (Used: " + MoneyUtils.format(used) + ")";
        }
        return base;
    }
}
