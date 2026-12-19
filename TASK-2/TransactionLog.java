import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * Immutable audit record representing a single financial transaction or security event.
 * Implemented as a Java 17 record to guarantee audit trail immutability.
 */
public record TransactionLog(
        String transactionId,
        LocalDateTime timestamp,
        String accountNumber,
        TransactionType transactionType,
        TransactionStatus status,
        BigDecimal amount,
        BigDecimal resultingBalance,
        String description) {

    private static final DateTimeFormatter DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public TransactionLog {
        Objects.requireNonNull(transactionId, "transactionId cannot be null");
        Objects.requireNonNull(timestamp, "timestamp cannot be null");
        Objects.requireNonNull(accountNumber, "accountNumber cannot be null");
        Objects.requireNonNull(transactionType, "transactionType cannot be null");
        Objects.requireNonNull(status, "status cannot be null");
        amount = MoneyUtils.scale(amount);
        resultingBalance = MoneyUtils.scale(resultingBalance);
        description = description == null ? "" : description;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public TransactionType getTransactionType() {
        return transactionType;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getResultingBalance() {
        return resultingBalance;
    }

    public String getDescription() {
        return description;
    }

    /**
     * Formats this audit log entry as an aligned console table row.
     *
     * @return formatted audit line
     */
    public String toFormattedRow() {
        return String.format("%-10s | %-19s | %-20s | %-7s | %12s | %13s | %s",
                transactionId,
                timestamp.format(DISPLAY_FORMAT),
                transactionType.getLabel(),
                status,
                MoneyUtils.format(amount),
                MoneyUtils.format(resultingBalance),
                description);
    }

    @Override
    public String toString() {
        return toFormattedRow();
    }
}
