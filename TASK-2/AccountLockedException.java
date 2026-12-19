/**
 * Thrown when an authenticated action is attempted on a locked customer profile or account.
 */
public class AccountLockedException extends BankingException {

    private static final long serialVersionUID = 1L;

    private final String subjectId;

    /**
     * Creates an exception for a locked customer or account.
     *
     * @param subjectId identifier of the locked customer or account
     */
    public AccountLockedException(String subjectId) {
        super("Security lock active for " + subjectId
                + ". Maximum failed PIN attempts exceeded; administrative unlock required.");
        this.subjectId = subjectId;
    }

    public String getSubjectId() {
        return subjectId;
    }
}
