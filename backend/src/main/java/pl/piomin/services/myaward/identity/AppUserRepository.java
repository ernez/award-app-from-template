package pl.piomin.services.myaward.identity;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Persistence of {@link AppUser}; the upsert is a single statement so concurrent first calls cannot collide. The email is
 * optional in tokens, so its absence never erases a known address (trade-off: a user cannot clear an address through a
 * token); a present email replaces the stored one.
 */
public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findBySubject(String subject);

    @Modifying
    @Query(value = """
            INSERT INTO app_user (subject, email, display_name)
            VALUES (:subject, :email, :displayName)
            ON CONFLICT (subject) DO UPDATE
               SET email = COALESCE(EXCLUDED.email, app_user.email),
                   display_name = EXCLUDED.display_name,
                   last_seen_at = now()
            """, nativeQuery = true)
    void recordSeen(@Param("subject") String subject,
                    @Param("email") String email,
                    @Param("displayName") String displayName);
}
