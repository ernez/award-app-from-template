package pl.piomin.services.myaward.identity;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records that a token subject has been seen. The values come from token claims the identity provider builds from user
 * input, so they are bounded to the column sizes here: a long name must never turn a valid token into a 500 (WR-08).
 */
@Service
@Transactional(readOnly = true)
public class AppUserService {

    /** Column sizes of {@code app_user} (V1__create_app_user.sql); PostgreSQL counts characters, not UTF-16 units. */
    static final int DISPLAY_NAME_MAX = 255;
    static final int EMAIL_MAX = 320;

    private final AppUserRepository repository;

    public AppUserService(AppUserRepository repository) {
        this.repository = repository;
    }

    /**
     * Creates the row on first sight of the subject and refreshes email, name and last seen time afterwards. A display
     * name longer than the column is cut at a character boundary; an email longer than the column is not stored (a
     * cut address would be a different, wrong one). The caller keeps returning the full values to the client.
     */
    @Transactional
    public void recordSeen(String subject, String email, String displayName) {
        repository.recordSeen(subject, bounded(email, EMAIL_MAX, false), bounded(displayName, DISPLAY_NAME_MAX, true));
    }

    static String bounded(String value, int maxCodePoints, boolean truncate) {
        if (value == null || value.codePointCount(0, value.length()) <= maxCodePoints) {
            return value;
        }
        return truncate ? value.substring(0, value.offsetByCodePoints(0, maxCodePoints)) : null;
    }
}
