package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import pl.piomin.services.myaward.shared.Role;

/**
 * An unresponsive Keycloak must make the adapter fail within its read timeout, not hang the caller (review WR-05).
 * A local server socket accepts the connection and never answers, so the test needs neither Docker nor a network.
 */
class KeycloakIdentityAdminTimeoutTest {

    @Test
    void aKeycloakThatAcceptsTheConnectionButNeverAnswersFailsWithinTheReadTimeout() throws Exception {
        try (ServerSocket silent = new ServerSocket(0)) {
            List<Socket> held = new ArrayList<>();
            Thread acceptor = Thread.startVirtualThread(() -> acceptAndHold(silent, held));
            KeycloakIdentityAdmin adapter = new KeycloakIdentityAdmin(
                    new KeycloakAdminProperties("http://localhost:" + silent.getLocalPort(), "myaward", "myaward-backend", "s3cret-value"),
                    Duration.ofSeconds(2), Duration.ofSeconds(1));
            try {
                long started = System.nanoTime();

                assertThatThrownBy(() -> adapter.ensureUser("someone@example.test", "Some One", "pw-0123456789ab", Set.of(Role.SHOPPER)))
                        .isInstanceOf(IdentityAdminException.class)
                        .hasMessageNotContaining("s3cret-value")
                        .hasNoCause();

                assertThat(Duration.ofNanos(System.nanoTime() - started)).as("time until the call failed").isLessThan(Duration.ofSeconds(10));
                assertThat(held).as("the adapter did reach the socket").isNotEmpty();
            } finally {
                adapter.close();
                acceptor.interrupt();
                synchronized (held) {
                    for (Socket socket : held) {
                        socket.close();
                    }
                }
            }
        }
    }

    @Test
    void theDefaultBoundsAreFiniteAndShort() {
        assertThat(KeycloakIdentityAdmin.CONNECT_TIMEOUT).isPositive().isLessThanOrEqualTo(Duration.ofSeconds(10));
        assertThat(KeycloakIdentityAdmin.READ_TIMEOUT).isPositive().isLessThanOrEqualTo(Duration.ofSeconds(30));
    }

    private static void acceptAndHold(ServerSocket server, List<Socket> held) {
        try {
            while (!server.isClosed()) {
                Socket socket = server.accept();
                synchronized (held) {
                    held.add(socket);
                }
            }
        } catch (IOException ignored) {
            // the server socket was closed at the end of the test
        }
    }
}
