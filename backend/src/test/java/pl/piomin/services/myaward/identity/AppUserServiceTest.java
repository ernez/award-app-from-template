package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/** The bounds of the stored values, without a database (the database side is covered by AppUserIT). */
class AppUserServiceTest {

    private final AppUserRepository repository = mock(AppUserRepository.class);
    private final AppUserService service = new AppUserService(repository);

    @Test
    void shortValuesPassThroughUnchanged() {
        service.recordSeen("s", "a@b.test", "Ann Short");

        verify(repository).recordSeen("s", "a@b.test", "Ann Short");
    }

    @Test
    void aLongNameIsCutToTheColumnSizeAndTheSubjectIsUntouched() {
        ArgumentCaptor<String> name = ArgumentCaptor.forClass(String.class);

        service.recordSeen("subject-1", "a@b.test", "L".repeat(1000));

        verify(repository).recordSeen(eq("subject-1"), eq("a@b.test"), name.capture());
        assertThat(name.getValue()).hasSize(AppUserService.DISPLAY_NAME_MAX);
    }

    @Test
    void nullsStayNullSoTheDatabaseConstraintsStillDecide() {
        service.recordSeen("s", null, null);

        verify(repository).recordSeen("s", null, null);
    }

    @Test
    void anOverlongEmailBecomesNullInsteadOfAWrongAddress() {
        ArgumentCaptor<String> email = ArgumentCaptor.forClass(String.class);

        service.recordSeen("s", "e".repeat(AppUserService.EMAIL_MAX + 1), "Name");

        verify(repository).recordSeen(eq("s"), email.capture(), any());
        assertThat(email.getValue()).isNull();
    }

    @Test
    void anEmailOfExactlyTheLimitIsKept() {
        String exact = "e".repeat(AppUserService.EMAIL_MAX);

        service.recordSeen("s", exact, "Name");

        verify(repository).recordSeen("s", exact, "Name");
    }

    @Test
    void boundedNeverSplitsASurrogatePair() {
        String emoji = "😀";

        String cut = AppUserService.bounded(emoji.repeat(10), 3, true);

        assertThat(cut).isEqualTo(emoji.repeat(3));
        assertThat(Character.isHighSurrogate(cut.charAt(cut.length() - 2))).isTrue();
    }

    @Test
    void aSubjectOverTheColumnSizeIsRefusedBeforeAnyDatabaseCall() {
        String subject = "s".repeat(AppUserService.SUBJECT_MAX + 1);

        assertThatThrownBy(() -> service.recordSeen(subject, "a@b.test", "Name"))
                .isInstanceOf(InvalidBearerTokenException.class)
                .message().doesNotContain(subject);
        verifyNoInteractions(repository);
    }

    @Test
    void aSubjectOfExactlyTheColumnSizePassesThroughUncut() {
        String exact = "s".repeat(AppUserService.SUBJECT_MAX);

        service.recordSeen(exact, "a@b.test", "Name");

        verify(repository).recordSeen(exact, "a@b.test", "Name");
    }

    @Test
    void theSubjectLimitCountsCharactersNotUtf16Units() {
        String exact = "\uD83D\uDE00".repeat(AppUserService.SUBJECT_MAX);
        String over = exact + "x";

        service.recordSeen(exact, null, "Name");
        verify(repository).recordSeen(exact, null, "Name");

        assertThatThrownBy(() -> service.recordSeen(over, null, "Name"))
                .isInstanceOf(InvalidBearerTokenException.class);
    }
}
