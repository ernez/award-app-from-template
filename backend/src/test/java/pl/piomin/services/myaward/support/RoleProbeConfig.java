package pl.piomin.services.myaward.support;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import pl.piomin.services.testprobe.api.ProbeApi;
import pl.piomin.services.testprobe.api.model.PagedModel;
import pl.piomin.services.testprobe.api.model.PagedModelPage;
import pl.piomin.services.testprobe.api.model.ProbeItemCreateRequest;
import pl.piomin.services.testprobe.api.model.ProbeResponse;
import pl.piomin.services.testprobe.api.model.Reference;

/**
 * Test-only endpoints that implement the interface generated from {@code probe-contract.json}. They exist so the
 * role matrix, validation and paging run against generated mappings; they are never component-scanned and never
 * part of {@code contract/openapi.json}.
 */
@TestConfiguration(proxyBeanMethods = false)
public class RoleProbeConfig {

    @Bean
    ProbeState probeState() {
        return new ProbeState();
    }

    /** What the list probe received, for the test to read. */
    public static class ProbeState {

        private volatile Pageable lastPageable;
        private volatile List<String> lastRawSort;

        public Pageable lastPageable() {
            return lastPageable;
        }

        /** The {@code sort} argument exactly as the generated interface delivered it. */
        public List<String> lastRawSort() {
            return lastRawSort;
        }
    }

    // A member class of this configuration: registered with it (never by component scanning, which skips test
    // configurations), so it exists only in contexts that import RoleProbeConfig.
    @RestController
    public static class ProbeController implements ProbeApi {

        public static final String LEAK_MARKER = "internal-detail-must-not-leak";

        private final ProbeState state;

        public ProbeController(ProbeState state) {
            this.state = state;
        }

        @Override
        public ResponseEntity<ProbeResponse> probeAdmin() {
            return ok();
        }

        @Override
        public ResponseEntity<ProbeResponse> probeCompany() {
            return ok();
        }

        @Override
        public ResponseEntity<ProbeResponse> probeShopper() {
            return ok();
        }

        @Override
        public ResponseEntity<ProbeResponse> probeCustomer() {
            return ok();
        }

        @Override
        public ResponseEntity<ProbeResponse> boom() {
            throw new IllegalStateException(LEAK_MARKER);
        }

        @Override
        public ResponseEntity<Reference> createProbeItem(ProbeItemCreateRequest request) {
            return ResponseEntity.status(HttpStatus.CREATED).body(new Reference(1L, request.getName()));
        }

        @Override
        public ResponseEntity<PagedModel> listProbeItems(String q, Integer page, Integer size, List<String> sort) {
            Pageable pageable = PageRequest.of(page == null ? 0 : page, size == null ? 20 : size, toSort(sort));
            state.lastPageable = pageable;
            state.lastRawSort = sort;
            PagedModelPage pageInfo = new PagedModelPage(
                    (long) pageable.getPageNumber(), (long) pageable.getPageSize(), 3L, 2L);
            return ResponseEntity.ok(new PagedModel(List.of(new Reference(1L, "one"), new Reference(2L, "two")), pageInfo));
        }

        private static ResponseEntity<ProbeResponse> ok() {
            return ResponseEntity.ok(new ProbeResponse(true));
        }

        /**
         * Spring splits a single {@code sort=label,asc} into two list elements but keeps the repeated form
         * {@code sort=label,asc&sort=id,desc} as two whole elements; accept both.
         */
        static Sort toSort(List<String> raw) {
            if (raw == null || raw.isEmpty()) {
                return Sort.unsorted();
            }
            List<Sort.Order> orders = new ArrayList<>();
            for (String element : raw) {
                if (element.contains(",")) {
                    String[] parts = element.split(",", 2);
                    orders.add(new Sort.Order(Sort.Direction.fromString(parts[1].trim()), parts[0].trim()));
                } else if (isDirection(element) && !orders.isEmpty()) {
                    Sort.Order last = orders.remove(orders.size() - 1);
                    orders.add(new Sort.Order(Sort.Direction.fromString(element.trim()), last.getProperty()));
                } else {
                    orders.add(Sort.Order.by(element.trim()));
                }
            }
            return Sort.by(orders);
        }

        private static boolean isDirection(String value) {
            return "asc".equalsIgnoreCase(value.trim()) || "desc".equalsIgnoreCase(value.trim());
        }
    }
}
