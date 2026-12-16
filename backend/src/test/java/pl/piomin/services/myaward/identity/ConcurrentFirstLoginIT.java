package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import pl.piomin.services.myaward.support.PostgresContainerConfig;
import pl.piomin.services.myaward.support.TestJwtIssuer;

/**
 * Concurrent first logins in real PostgreSQL 18: the upsert must leave one row per subject and no caller may see a
 * unique violation or a 500, whether it comes through the service or through HTTP.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfig.class)
class ConcurrentFirstLoginIT {

    private static final int THREADS = 8;

    @Autowired
    AppUserService service;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    /** Runs every task on its own thread, released together; returns each task's result or its thrown exception. */
    private static <T> List<Object> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            CountDownLatch ready = new CountDownLatch(tasks.size());
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    try {
                        return task.call();
                    } catch (Throwable t) {
                        return t;
                    }
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private int rows(String subject) {
        return jdbc.queryForObject("SELECT count(*) FROM app_user WHERE subject = ?", Integer.class, subject);
    }

    private Instant lastSeen(String subject) {
        return jdbc.queryForObject("SELECT last_seen_at FROM app_user WHERE subject = ?", Instant.class, subject);
    }

    @Test
    void concurrentServiceCallsForOneNewSubjectLeaveOneRowAndAllSucceed() throws Exception {
        String subject = "race-service-same";
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            int n = i;
            tasks.add(() -> {
                service.recordSeen(subject, "same@example.test", "Name " + n);
                return "ok";
            });
        }

        List<Object> results = runTogether(tasks);

        assertThat(results).allMatch("ok"::equals);
        assertThat(rows(subject)).isEqualTo(1);
        Instant afterBurst = lastSeen(subject);
        service.recordSeen(subject, "same@example.test", "Later");
        assertThat(lastSeen(subject)).isAfter(afterBurst);
    }

    @Test
    void concurrentHttpCallsForOneNewSubjectAllReturn200AndLeaveOneRow() throws Exception {
        String subject = "race-http-same";
        String token = TestJwtIssuer.token().subject(subject).name("Racer").email("racer@example.test")
                .roles("customer").build();
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andReturn().getResponse().getStatus());
        }

        List<Object> statuses = runTogether(tasks);

        assertThat(statuses).containsOnly(200);
        assertThat(rows(subject)).isEqualTo(1);
        Instant afterBurst = lastSeen(subject);
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
        assertThat(lastSeen(subject)).isAfter(afterBurst);
    }

    @Test
    void concurrentCallsForDifferentSubjectsEachGetTheirOwnRow() throws Exception {
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            String token = TestJwtIssuer.token().subject("race-diff-" + i).name("User " + i).roles("shopper").build();
            tasks.add(() -> mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andReturn().getResponse().getStatus());
        }

        List<Object> statuses = runTogether(tasks);

        assertThat(statuses).containsOnly(200);
        for (int i = 0; i < THREADS; i++) {
            assertThat(rows("race-diff-" + i)).as("rows for subject %d", i).isEqualTo(1);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app_user WHERE subject LIKE 'race-diff-%'", Integer.class))
                .isEqualTo(THREADS);
    }

    @Test
    void aFailingCallIsReportedNotSwallowedByTheHarness() throws Exception {
        // Negative control for the harness itself: a blank subject violates the CHECK constraint and must surface.
        List<Callable<Object>> tasks = List.of(() -> {
            service.recordSeen(" ", null, "Blank");
            return "ok";
        });

        List<Object> results = runTogether(tasks);

        assertThat(results.get(0)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(rows(" ")).isZero();
    }
}
