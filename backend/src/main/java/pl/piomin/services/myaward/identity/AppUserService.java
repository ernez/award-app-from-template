package pl.piomin.services.myaward.identity;

import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records that a token subject has been seen. The values come from token claims the identity provider builds from user
 * input, so they are bounded to the column sizes here: a long name must never turn a valid token into a 500 (WR-08).
 * The subject is the identity itself, so an oversized one is refused (401) instead of cut: a cut subject would be a
 * different, wrong identity and could collide with another user's row.
 */
@Service
@Transactional(readOnly = true)
public class AppUserService {

    /** Column sizes of {@code app_user} (V1__create_app_user.sql); PostgreSQL counts characters, not UTF-16 units. */
    static final int DISPLAY_NAME_MAX = 255;
    static final int EMAIL_MAX = 320;
    static final int SUBJECT_MAX = 64;

    private final AppUserRepository repository;

    public AppUserService(AppUserRepository repository) {
        this.repository = repository;
    }

    /**
     * Creates the row on first sight of the subject and refreshes email, name and last seen time afterwards. A display
     * name longer than the column is cut at a character boundary; an email longer than the column is not stored (a
     * cut address would be a different, wrong one). The caller keeps returning the full values to the client.
     *
     * @throws InvalidBearerTokenException when the subject is longer than the column; an authentication failure, so
     *         the security filter chain answers 401 with a bearer challenge instead of the catch-all 500. The message
     *         does not echo the subject. Null and blank subjects are left to the database constraints, as before.
     */
    @Transactional
    public void recordSeen(String subject, String email, String displayName) {
        if (subject != null && subject.codePointCount(0, subject.length()) > SUBJECT_MAX) {
            throw new InvalidBearerTokenException("The token subject is too long");
        }
        repository.recordSeen(subject, bounded(email, EMAIL_MAX, false), bounded(displayName, DISPLAY_NAME_MAX, true));
    }

    static String bounded(String value, int maxCodePoints, boolean truncate) {
        if (value == null || value.codePointCount(0, value.length()) <= maxCodePoints) {
            return value;
        }
        return truncate ? value.substring(0, value.offsetByCodePoints(0, maxCodePoints)) : null;
    }
}
