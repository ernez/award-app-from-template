package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import pl.piomin.services.myaward.support.PostgresContainerConfig;

/** Flyway owns the schema, Hibernate only validates it, and the upsert behaves in real PostgreSQL 18. */
@SpringBootTest
@Import(PostgresContainerConfig.class)
class AppUserIT {

    @Autowired
    AppUserService service;

    @Autowired
    AppUserRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Environment environment;

    private int rows(String subject) {
        return jdbc.queryForObject("SELECT count(*) FROM app_user WHERE subject = ?", Integer.class, subject);
    }

    @Test
    void flywayAppliedTheFirstMigrationAndHibernateOnlyValidates() {
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_name = 'app_user'", Integer.class))
                .isEqualTo(1);
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    @Test
    void recordingTheSameSubjectTwiceKeepsOneRowAndMovesLastSeenForward() {
        service.recordSeen("it-twice", "first@example.test", "First Name");
        AppUser first = repository.findBySubject("it-twice").orElseThrow();

        service.recordSeen("it-twice", "second@example.test", "Second Name");
        AppUser second = repository.findBySubject("it-twice").orElseThrow();

        assertThat(rows("it-twice")).isEqualTo(1);
        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(second.getLastSeenAt()).isAfter(first.getLastSeenAt());
        assertThat(second.getFirstSeenAt()).isEqualTo(first.getFirstSeenAt());
        assertThat(second.getEmail()).isEqualTo("second@example.test");
        assertThat(second.getDisplayName()).isEqualTo("Second Name");
        assertThat(second.getSubject()).isEqualTo("it-twice");
    }

    @Test
    void differentSubjectsCreateDifferentRows() {
        service.recordSeen("it-a", null, "A");
        service.recordSeen("it-b", null, "B");

        assertThat(rows("it-a")).isEqualTo(1);
        assertThat(rows("it-b")).isEqualTo(1);
        assertThat(repository.findBySubject("it-a").orElseThrow().getEmail()).isNull();
    }

    @Test
    void blankSubjectViolatesTheCheckConstraint() {
        assertThatThrownBy(() -> service.recordSeen("   ", null, "Blank"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_app_user_subject_not_blank");
        assertThatThrownBy(() -> service.recordSeen("", null, "Empty"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void missingDisplayNameIsRefusedByTheDatabase() {
        assertThatThrownBy(() -> service.recordSeen("it-no-name", null, null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(rows("it-no-name")).isZero();
    }

    @Test
    void aDisplayNameLongerThanTheColumnIsStoredCutAtTheLimitInsteadOfFailing() {
        String longName = "N".repeat(400);

        service.recordSeen("it-long-name", "long@example.test", longName);

        assertThat(repository.findBySubject("it-long-name").orElseThrow().getDisplayName())
                .hasSize(AppUserService.DISPLAY_NAME_MAX)
                .isEqualTo(longName.substring(0, AppUserService.DISPLAY_NAME_MAX));
    }

    @Test
    void aNameOfExactlyTheLimitIsStoredWhole() {
        String exact = "E".repeat(AppUserService.DISPLAY_NAME_MAX);

        service.recordSeen("it-exact-name", null, exact);

        assertThat(repository.findBySubject("it-exact-name").orElseThrow().getDisplayName()).isEqualTo(exact);
    }

    @Test
    void aLongNameOfSupplementaryCharactersIsNotCutInsideACharacter() {
        String emoji = "\uD83D\uDE00"; // one character, two UTF-16 units
        service.recordSeen("it-emoji-name", null, emoji.repeat(300));

        String stored = repository.findBySubject("it-emoji-name").orElseThrow().getDisplayName();
        assertThat(stored.codePointCount(0, stored.length())).isEqualTo(AppUserService.DISPLAY_NAME_MAX);
        assertThat(stored).isEqualTo(emoji.repeat(AppUserService.DISPLAY_NAME_MAX));
    }

    @Test
    void anEmailLongerThanTheColumnIsNotStoredAndDoesNotFailTheCall() {
        String tooLong = "x".repeat(330) + "@example.test";

        service.recordSeen("it-long-email", tooLong, "Has Long Email");

        AppUser stored = repository.findBySubject("it-long-email").orElseThrow();
        assertThat(stored.getEmail()).isNull();
        assertThat(stored.getDisplayName()).isEqualTo("Has Long Email");
    }

    @Test
    void unknownSubjectIsNotFound() {
        assertThat(repository.findBySubject("it-never-seen")).isEmpty();
    }

    @Test
    void aLaterTokenWithoutAnEmailKeepsTheStoredEmailButStillUpdatesNameAndLastSeen() {
        service.recordSeen("it-keep-email", "kept@example.test", "Before");
        AppUser first = repository.findBySubject("it-keep-email").orElseThrow();

        service.recordSeen("it-keep-email", null, "After");
        AppUser second = repository.findBySubject("it-keep-email").orElseThrow();

        assertThat(second.getEmail()).isEqualTo("kept@example.test");
        assertThat(second.getDisplayName()).isEqualTo("After");
        assertThat(second.getLastSeenAt()).isAfter(first.getLastSeenAt());
    }

    @Test
    void aLaterOverlongEmailAlsoKeepsTheStoredEmail() {
        service.recordSeen("it-keep-email-long", "kept2@example.test", "Name");

        service.recordSeen("it-keep-email-long", "x".repeat(330) + "@example.test", "Name");

        assertThat(repository.findBySubject("it-keep-email-long").orElseThrow().getEmail())
                .isEqualTo("kept2@example.test");
    }

    @Test
    void aLaterNonNullEmailReplacesTheStoredOne() {
        service.recordSeen("it-replace-email", "old@example.test", "Name");

        service.recordSeen("it-replace-email", "new@example.test", "Name");

        assertThat(repository.findBySubject("it-replace-email").orElseThrow().getEmail())
                .isEqualTo("new@example.test");
    }

    @Test
    void aSubjectOfExactlyTheColumnSizeIsStored() {
        String subject = "b".repeat(AppUserService.SUBJECT_MAX);

        service.recordSeen(subject, null, "Boundary");

        assertThat(rows(subject)).isEqualTo(1);
    }

    @Test
    void aSubjectOfSupplementaryCharactersIsCountedInCharactersNotUtf16Units() {
        String subject = "\uD83D\uDE00".repeat(AppUserService.SUBJECT_MAX); // 64 characters, 128 UTF-16 units

        service.recordSeen(subject, null, "Emoji");

        assertThat(rows(subject)).isEqualTo(1);
    }

    @Test
    void aSubjectOverTheColumnSizeIsRefusedAndWritesNoRow() {
        String subject = "c".repeat(AppUserService.SUBJECT_MAX + 1);

        assertThatThrownBy(() -> service.recordSeen(subject, null, "Too Long"))
                .isInstanceOf(InvalidBearerTokenException.class);

        assertThat(rows(subject)).isZero();
        assertThat(rows(subject.substring(0, AppUserService.SUBJECT_MAX))).as("no cut identity").isZero();
    }
}
