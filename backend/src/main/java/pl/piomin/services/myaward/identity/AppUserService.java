package pl.piomin.services.myaward.identity;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records that a token subject has been seen. */
@Service
@Transactional(readOnly = true)
public class AppUserService {

    private final AppUserRepository repository;

    public AppUserService(AppUserRepository repository) {
        this.repository = repository;
    }

    /** Creates the row on first sight of the subject and refreshes email, name and last seen time afterwards. */
    @Transactional
    public void recordSeen(String subject, String email, String displayName) {
        repository.recordSeen(subject, email, displayName);
    }
}
