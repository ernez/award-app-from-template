# REST API Built for a UI (OpenAPI Contract)

Rules for an API whose web UI (or other client) is **generated from its OpenAPI contract**, for example a UI made from [crud-ui-blueprint](https://github.com/mmartofel/crud-ui-blueprint). The UI builds its client code, forms, validation, error messages and login from the contract and from the values listed here. The UI never works around the contract, so every rule below is a requirement.

**When it applies** (see the `spring-conventions` skill, "REST API Built for a UI"): the user says the API backs a UI or generated clients; the project's `CLAUDE.md` / `AGENTS.md` names a UI; or the repo has `contract/openapi.json`, `docs/API-CONTRACT.md` or `docs/DEPLOY-CONVENTION.md`. The project's copies of these documents (taken unchanged from the UI template, never edited in the API repo) win over this file: `docs/API-CONTRACT.md` for the contract, `docs/DEPLOY-CONVENTION.md` for the deployment (section 11). A plain API does not load this file.

**Monorepo and other clients.** In a monorepo the API is the `backend/` module: `contract/openapi.json` and `deploy/` stay at the repository root: the spec stays at `contract/openapi.json`, the generator plugin's `inputSpec` is `${project.basedir}/../contract/openapi.json`, the optional drift-check test reads the spec path from the `contract.file` system property (default `contract/openapi.json`) and never writes it, and CI checks that path. The contract may have more than one consumer: the web SPA and Kotlin Multiplatform mobile clients. Rules for the non-browser clients (absolute base URL, a separate public OIDC client with custom-scheme redirect, error-code mapping, contract-change flow across clients) live in the `api-contract-sync` skill; nothing in this file may be relaxed for them, and a contract change is not done until every client regenerates from it.

Examples use a resource `Person` (tag `Persons`, path `/api/persons`, realm `person`) and a `Task` with an optional `assignee` (a Person). Replace them with your resources.

## 1. Endpoints

- Base path `/api` (not `/api/v1`). The UI calls relative URLs and production serves UI and API from one origin: **no CORS configuration**.
- Five operations per resource; the `operationId`s in the spec become the generated interface method names and the names of the UI's generated hooks, and controllers override them:

  | Method and path | operationId (generated method) | Success |
  |---|---|---|
  | `GET /api/persons` | `listPersons` | 200 `PagedModel` |
  | `GET /api/persons/{id}` | `getPerson` | 200 record |
  | `POST /api/persons` | `createPerson` | 201 record |
  | `PUT /api/persons/{id}` | `updatePerson` | 200 record |
  | `DELETE /api/persons/{id}` | `deletePerson` | 204 |

  Status codes are declared in the spec; the controller returns them in the `ResponseEntity`.

- `{id}` is `integer`/`int64` in the spec, generated as `Long`. One tag per resource (`Persons`), which with `useTags` yields one generated `PersonsApi` interface. The `bearer` HTTP/JWT scheme is declared in `components.securitySchemes` and required per operation in the spec.
- Schemas per direction: `PersonResponse`, `PersonCreateRequest`, `PersonUpdateRequest`, spec schemas generated into DTOs. Entities never appear.

## 2. OpenAPI Contract (spec-first)

`contract/openapi.json` is hand-written, committed, and the source of truth for the backend and every client. Nothing generates it from controllers. The backend generates its Spring interfaces and DTOs from it; springdoc is not the contract source and may remain only for an optional drift-check test (section "Lint, CI and the optional drift check" below) and/or Swagger UI.

Add `spring-boot-maven-plugin` with the `build-info` goal (`BuildProperties` and `/actuator/info` `build.version`, section 8) and `spring-boot-starter-validation` (the generated interfaces carry Jakarta Bean Validation annotations).

### Generator wiring

```xml
<properties>
    <openapi-generator.version>7.28.0</openapi-generator.version>
</properties>

<plugin>
    <groupId>org.openapitools</groupId>
    <artifactId>openapi-generator-maven-plugin</artifactId>
    <version>${openapi-generator.version}</version>
    <executions>
        <execution>
            <goals>
                <goal>generate</goal>
            </goals>
            <configuration>
                <inputSpec>${project.basedir}/../contract/openapi.json</inputSpec>
                <generatorName>spring</generatorName>
                <output>${project.build.directory}/generated-sources/openapi</output>
                <apiPackage>pl.piomin.services.api</apiPackage>        <!-- per product, under the base package -->
                <modelPackage>pl.piomin.services.api.model</modelPackage>
                <generateSupportingFiles>false</generateSupportingFiles>
                <configOptions>
                    <interfaceOnly>true</interfaceOnly>
                    <skipDefaultInterface>true</skipDefaultInterface>
                    <openApiNullable>false</openApiNullable>
                    <useBeanValidation>true</useBeanValidation>
                    <useSpringBoot4>true</useSpringBoot4>
                    <useJackson3>true</useJackson3>
                    <useTags>true</useTags>
                    <documentationProvider>none</documentationProvider>
                    <annotationLibrary>none</annotationLibrary>
                </configOptions>
            </configuration>
        </execution>
    </executions>
</plugin>
```

The output goes to `target/generated-sources`, which the plugin adds as a source root. It is never committed and never hand-edited.

| Option | Why |
|--------|-----|
| `interfaceOnly=true` | Controllers implement the generated `XxxApi` interfaces. Never leave it off: the spike showed it emits a broken stub controller |
| `skipDefaultInterface=true` | No default method bodies that answer 501; a missing implementation is a compile error |
| `openApiNullable=false` | No `JsonNullable` wrappers (optional fields are plain types, section 4) |
| `useBeanValidation=true` | Spec constraints become Jakarta annotations (`@NotNull`, `@Size`, `@Pattern`, `@Valid`) |
| `useSpringBoot4=true`, `useJackson3=true` | Boot 4 packages and `tools.jackson`, not `com.fasterxml.jackson` |
| `useTags=true` | One `XxxApi` interface per tag, one per resource |
| `documentationProvider=none`, `annotationLibrary=none` | Generated code carries no springdoc or swagger annotations |
| `generateSupportingFiles=false` | No sample application, pom or configuration classes next to the generated sources |

### Controllers and generated code

A controller is a `@RestController` that implements the generated `XxxApi`; mapping, validation and parameter annotations come from the interface, and the controller delegates to the service. To change a signature or a DTO, change the spec. Renaming an operationId or a property breaks the build on purpose: the compile errors are the migration list.

### Schema rules

The UI generates TypeScript types and Zod validation from the same spec.

| Rule | How |
|------|-----|
| Always-present response fields are required (at least `id`, `version`) | listed in the schema's `required` |
| Server-set fields only in responses | `createdAt`/`updatedAt` as `type: string, format: date-time` with `readOnly: true` |
| Enums | `type: string, enum: [...]` with `UPPER_CASE` values; the UI shows translated labels |
| Dates | `format: date` and `format: date-time` |
| Required text | in `required` with `minLength: 1` and `maxLength: N` |
| Patterns | `pattern` must compile as JavaScript (the UI runs `new RegExp`) and as Java (the generator emits `@Pattern`): no `(?s)`, `(?i)`, possessive quantifiers, atomic groups, `\A`, `\Z`, `\z`, `\p{javaLowerCase}` |
| A rule the spec keywords cannot express | a `description`, enforcement in the service with a test, and the same DB `CHECK`; when a keyword exists (for example `multipleOf: 0.5`), check whether the generator emits a matching annotation and otherwise enforce it in the service |
| Field with a default | `default:` on the request property, the entity setter maps null to it (`Objects.requireNonNullElse`), the migration has the same `DEFAULT` |
| Version | `info.version` equals the Maven project version, asserted by a test; every contract change bumps it, a breaking change bumps MAJOR |

### Spec-first pitfalls

- Do not leave `interfaceOnly` off (broken stub controller).
- `servers` is a fixed relative `/` entry, so the file has no host or port.
- Error responses are written into the spec by hand, with the convention that used to live in a code customizer: Problem Details (`application/problem+json`, referencing schema `Problem`): 400 and 409 on POST/PUT, 400 on list GETs, 404 on `{id}` paths, 409 `in-use` on DELETE of a referenced resource.
- Success statuses (201 create, 204 delete) are declared in the spec.

### Lint, CI and the optional drift check

- CI validates the spec on every `contract/**` change: generator `validate` (CLI, or the Maven plugin's `validate` goal) or Spectral. The `generate` goal also fails on an invalid spec unless `skipValidateSpec` is set, which must never be set. `mvn -B verify` regenerates and compiles the backend.
- Optional: if springdoc is kept, a drift-check test compares `/v3/api-docs` with the spec on paths, methods, operationIds, response codes and `info.version`. It never writes the file, and it needs the Testcontainers context: without Docker/Podman it is skipped, so check the report shows it ran.

### Spike evidence

Local spike on Boot 4.2.0 with OpenAPI Generator 7.28.0 (`spring` generator, options above): the output compiled, 5 MockMvc tests passed (positive and negative bean validation), and renaming an operationId broke the build as intended.

### Verified in the first backend phase (plan 01-01)

The gaps the spike left open were checked on Boot 4.2.0 with OpenAPI Generator 7.28.0 (see the evidence in the phase 1 plan 01-01 summary):

- **Problem Details mapping of validation errors: works**, with an `ApiExceptionHandler` that covers three exception types. A request body violation arrives as `MethodArgumentNotValidException`; a query-parameter violation arrives as `jakarta.validation.ConstraintViolationException` (the generated interface carries `@Validated`, so the AOP validation proxy wins and `HandlerMethodValidationException` never occurs); a non-numeric parameter arrives as `MethodArgumentTypeMismatchException`. All three become 400 `application/problem+json` with `errors[{field, code, message}]`, never 500. The generated `@Size(min=1)` on a required text means an empty value must be mapped to `required` by checking the rejected value.
- **Spring Security on generated interfaces: works.** Role matchers, 401 and 403 hold on controllers that implement generated interfaces. Spring Security 7 adds a `FACTOR_BEARER` authority to every bearer token (filter on the `ROLE_` prefix when asserting authorities), and a catch-all `@ExceptionHandler(Exception.class)` would turn an `AccessDeniedException` raised inside a controller into a 500, so the handler rethrows `AccessDeniedException` and `AuthenticationException`.
- **Spring Modulith with generated packages: works only if the module that holds the generated packages is `OPEN`** (`@ApplicationModule(type = OPEN)` on the `shared` package). Without it `ApplicationModules.verify()` fails with "Module 'identity' depends on non-exposed type ...shared.api.MeApi". Modulith 2.2.0 runs on Boot 4.2.0 (`starter-core` and `starter-test`).
- **Full-size spec (PagedModel, Reference, Problem, FieldError): works.** It generates, compiles and round-trips. `page`, `size` and `sort` arrive as plain typed arguments from which a `Pageable` is built; a single `sort=label,asc` arrives as the two elements `["label","asc"]` and the repeated form `sort=label,asc&sort=id,desc` as `["label,asc","id,desc"]`, so a controller must accept both.
- **`generateSupportingFiles`** works as a plugin parameter (not a `configOptions` entry); the generated tree holds only the `XxxApi` interfaces and the DTOs. The spec-validation goal `validate` exists in 7.28.0 and is bound to phase `validate`.

## 3. Errors

RFC 9457 Problem Details (`application/problem+json`, schema `Problem` with `status` and `title` required), from the `ApiExceptionHandler` in `web.md`. Field errors go into `errors: [{field, code, message}]`, schema `FieldError` with `code` and `message` required.

- `code` is a documented string enum the UI translates. Use exactly this vocabulary and do not invent synonyms (`too-long`, `pattern`, ...); a constraint without its own code maps to `invalid`:

  | Code | Source |
  |---|---|
  | `required` | `@NotBlank`, `@NotNull` (an empty required text breaks `@NotBlank` and `@Size(min = 1)`: report only `required`) |
  | `email` | `@Email` |
  | `past` | `@Past` |
  | `unique` | unique constraint violation, by constraint name (409) |
  | `invalid` | every other constraint (`@Size`, `@Pattern`, `@Min`, `@Max`, ...), bad filter values |
  | `date-range` | cross-field rule, reported on the later field (`@DateRange` in `web.md`) |
  | `not-found` | unknown `<relation>Id` in a request (400) |
  | `in-use` | delete of a record that is still referenced (409, no `field`) |

  List them as the `enum` of `FieldError.code` in the spec. A new code is a contract change: add it to the mapping, the enum, the README and the tests, and tell the UI team (it needs a translation).
- `message` is an English fallback only. `field` is absent only for record-level errors (`in-use`).
- Status codes the UI handles: 400 (field errors on the form), 401 (re-login), 403 ("no access"), 404 ("not found" page), **409 with `errors`** (field conflict, e.g. `unique`, or `in-use`), **409 without `errors`** (stale `version`: the UI offers a reload). Never return a stale-version 409 with `errors`.

Prepared errors for relations, rendered by `ResponseEntityExceptionHandler` without an extra `@ExceptionHandler`:

```java
/** 400: {@code field} references a record that does not exist. */
public static ErrorResponseException notFound(String field) {
    return problem(HttpStatus.BAD_REQUEST, "Referenced record does not exist", new FieldMessage(field, NOT_FOUND, "does not exist"));
}

/** 409: the record is still referenced by other records and cannot be deleted. */
public static ErrorResponseException inUse(String detail, String message) {
    return problem(HttpStatus.CONFLICT, detail, new FieldMessage(null, IN_USE, message));
}

private static ErrorResponseException problem(HttpStatus status, String detail, FieldMessage error) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setProperty("errors", List.of(error));
    return new ErrorResponseException(status, problem, null);
}
```

## 4. Updates and Concurrency

- Responses include `version`. `<Resource>CreateRequest` has no `id` and no `version`.
- `PUT` replaces the whole record: `<Resource>UpdateRequest` has the same fields and constraints as the create request plus a required `version` from the last read. Optional fields sent as `null` or left out are cleared (the UI leaves a cleared field out of the request); a field with a default gets the default again. Optional fields are therefore not typed nullable in the contract (no `"null"` in `type`).
- The service compares the request's `version` with the loaded entity and throws `ObjectOptimisticLockingFailureException` on mismatch (409 without `errors`); see `jpa-patterns`, Optimistic Locking. `PUT` uses `saveAndFlush`, so `version` and `updatedAt` in the response are current.

## 5. Lists, Search and Filters

- `GET /api/persons?q=&page=&size=&sort=` plus optional filters, each a separate, typed query parameter (enum, `format: date`, boolean, `int64` id). Never one generic filter expression. Response: `PagedModel` `{content, page: {number, size, totalElements, totalPages}}`.
- `q` is a free-text search over the fields the API chooses, with `LIKE` wildcards escaped (`data.md`, Specifications). An empty or missing filter means "no filter"; filters combine with AND; an invalid value returns 400 with a field error named after the parameter.

```java
/** Optional list filters, combined with AND. */
public record TaskFilter(String q, Boolean done, TaskPriority priority, Long assigneeId) {

    public Specification<Task> toSpecification() {
        List<Specification<Task>> specs = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            specs.add(TaskSpecifications.search(q, "title", "description"));
        }
        if (done != null) {
            specs.add((root, query, cb) -> cb.equal(root.get("done"), done));
        }
        if (priority != null) {
            specs.add((root, query, cb) -> cb.equal(root.get("priority"), priority));
        }
        if (assigneeId != null) {
            specs.add((root, query, cb) -> cb.equal(root.get("assignee").get("id"), assigneeId));
        }
        return Specification.allOf(specs);
    }
}
```

The spec declares each filter and `page`, `size`, `sort` as separate typed query parameters (with their descriptions); the generated `listTasks` method receives them as individual arguments, from which the controller builds the `TaskFilter` and the `Pageable`.

## 6. Relations

- **Requests** reference a related record by id: `<relation>Id` (e.g. `assigneeId`), not required when the relation is optional and a plain `int64` (no nullable type): it is cleared like any optional field (section 4). An unknown id returns 400 with a field error on `<relation>Id`, code `not-found`.
- **Responses** embed a summary `<relation>: {id, label}` (both required), where `label` is the display name, so a list never needs one request per row:

  `Reference {id, label}` is a schema in the spec (both fields required) and a backend mapper builds the generated class from an entity (a null relation stays null).

- **Filter** on a relation: `<relation>Id` (the UI lists "tasks of this person" with it).
- **Delete** of a record that is still referenced: count the references and throw `inUse(...)` (409, `errors: [{code: "in-use", message}]`, no `field`); never cascade. The foreign key is `ON DELETE RESTRICT` as a backstop. Declare the 409 `in-use` response on that DELETE operation in the spec.
- **Loading:** `@EntityGraph(attributePaths = "assignee")` on the repository's `findAll(Specification, Pageable)` and `findById` (`open-in-view` is off). Writes are `@Transactional` and map the response inside the transaction (`jpa-patterns`, "Writing a Record with a Relation").
- **Tests:** none → A, A → B and A → none, unknown id (400 `not-found`) and delete in use (409 `in-use`), in integration tests against the real database.

## 7. Security and Keycloak

> **Project override (this product):** the roles are the four realm roles `admin`, `company`, `shopper`, `customer` (not the viewer/editor pair below), the realm file is `deploy/keycloak/myaward-realm.json` (not `deploy/base/realm.json`), the clients are `myaward-ui`, `myaward-customer`, `myaward-shopper` and the service-account client `myaward-backend`, and the ports are Keycloak 8080 and API 8081. The backend secret is not in the realm file; it is set after import by `deploy/scripts/set-backend-secret.mjs`. Where the text below differs, this note wins.

The UI logs in against a Keycloak realm with Authorization Code + PKCE, and its setup (`crud-ui-init`) expects this shape. For realm `<realm>`:

- **Roles:** realm roles `<realm>-viewer` (read) and `<realm>-editor` (read and write). Reads need either role; writes need `<realm>-editor`.
- **Clients:**
  - `<realm>-ui`: public, standard flow only, PKCE `S256`, `rootUrl` `${authBaseUrl}`, redirect URIs `/*` and `http://localhost:5173/*`, post-logout redirect URIs `/*##http://localhost:5173/*`, web origins `+`. The relative URIs resolve to the host the request came through, so sign-in works on any generated Route or Ingress host with no realm change, and a foreign host is rejected.
  - `<realm>-api`: confidential, service account with `<realm>-editor`, for `client_credentials` smoke tests. Its secret is a placeholder (`${<REALM>_API_CLIENT_SECRET}`): a fixed demo value in `docker-compose.yml`, a random one in the cluster Secret `<project>-oidc-client` (key `client-secret`).
- **Demo users:** `viewer` with `<realm>-viewer`, `editor` with `<realm>-editor`. The UI's e2e tests log in as them. Their passwords are placeholders too (`${DEMO_VIEWER_PASSWORD}`, `${DEMO_EDITOR_PASSWORD}`). They default to the user name in Docker Compose and on clusters, and are set on the first deploy of a publicly reachable cluster.
- **Internationalization** on: `en` (default) and `pl`; the login page follows the UI's `ui_locales`.
- **One realm file** `deploy/base/realm.json`, imported with `--import-realm` by Docker Compose (Keycloak `start-dev`, volume `./deploy/base/realm.json:/opt/keycloak/data/import/realm.json:ro`) and by Kubernetes (`configMapGenerator` in `deploy/base/kustomization.yaml`, so a changed file rolls a new pod). It holds **no host and no secret value**: Keycloak substitutes the `${ENV}` placeholders at import. `--import-realm` skips an existing realm: after a change run `docker compose up -d --force-recreate keycloak`.
- **In a cluster** Keycloak runs with `KC_PROXY_HEADERS=xforwarded` and no `KC_HOSTNAME`. It gets no Route or Ingress of its own: the browser reaches the realm's public paths (`/realms/<realm>/`, `/resources/`) through the UI's host, whose nginx proxies them; the master realm and `/admin` stay private. Keycloak builds every URL, the token issuer included, from the host the browser used. A fixed `KC_HOSTNAME` or absolute redirect URIs break sign-in as soon as the Route gets a generated host.
- **Ports:** Keycloak 8080, API 8081 (`server.port: ${SERVER_PORT:8081}`), PostgreSQL 5432.

```java
@Bean
SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    return http
            .authorizeHttpRequests(auth -> auth
                    .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/**").hasAnyRole(VIEWER, EDITOR)
                    .requestMatchers("/api/**").hasRole(EDITOR)
                    .anyRequest().authenticated())
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(realmRoles())))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(csrf -> csrf.disable())
            .build();
}

/** Maps Keycloak realm roles ({@code realm_access.roles}) to {@code ROLE_<role>} authorities. */
private static JwtAuthenticationConverter realmRoles() {
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(jwt -> {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof List<?> roles)) {
            return List.of();
        }
        return roles.stream().map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role)).toList();
    });
    return converter;
}
```

`/v3/api-docs/**` and the Swagger UI paths are permitted only if the optional springdoc drift check or Swagger UI is kept.

The JWT is validated with `spring.security.oauth2.resourceserver.jwt.jwk-set-uri: ${JWK_SET_URI:http://localhost:8080/realms/<realm>/protocol/openid-connect/certs}`. In a cluster the Deployment builds `JWK_SET_URI` from the ConfigMap keys `KEYCLOAK_URL` (`http://keycloak:8080`) and `REALM`: `value: $(KEYCLOAK_URL)/realms/$(REALM)/protocol/openid-connect/certs`. It points inside the cluster. Do not derive it from the issuer: the issuer is the public UI host, which the API pod may not reach. When the API also checks `iss`, the public issuer is a single value (`OIDC_ISSUER`) set in the environment overlay, never in `base`.

## 8. Status Endpoints

The UI footer polls `/actuator/health` for the API status and reads `/actuator/info` for its running version, both without a token:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info
  endpoint:
    health:
      show-components: always   # components (db, ...) without details
      probes:
        enabled: true
      group:
        readiness:
          include: readinessState,db
```

`build-info` fills `/actuator/info` `build.version`, equal to the contract's `info.version`. An integration test asserts both answer without a token, `health` lists `db`, `build.version` equals `info.version`, and `/actuator/env` returns 401 (`spring-testing-patterns`).

## 9. README "Connect a UI"

The README keeps a section with the values the UI's `crud-ui-init` asks for. Update it whenever a port, realm, client, user or role changes:

````markdown
## Connect a UI
`.env.local` of a crud-ui-blueprint UI for this API's local stack:
```
VITE_OIDC_AUTHORITY=http://localhost:8080/realms/<realm>
VITE_OIDC_CLIENT_ID=<realm>-ui
VITE_OIDC_ROLES_CLAIM=realm_access.roles
API_PROXY_TARGET=http://localhost:8081
CONTRACT_SOURCE=../<project>/contract/openapi.json
E2E_WRITER_USER=editor
E2E_WRITER_PASSWORD=editor
E2E_READER_USER=viewer
E2E_READER_PASSWORD=viewer
```
Read role `<realm>-viewer`, write role `<realm>-editor` (realm roles in `realm_access.roles`). The UI footer reads the
public `/actuator/health` (components) and `/actuator/info` (`build.version`).
````

## 10. Build Order and Definition of Done

Build order for a new API: copy `docs/API-CONTRACT.md` and `docs/DEPLOY-CONVENTION.md` from the UI template unchanged (crud-ui-blueprint's `docs/API-KICKSTART.md` also hands over a `CLAUDE.md` template); then the skeleton (`pom.xml` with `build-info` and actuator, `docker-compose.yml` with PostgreSQL and Keycloak and their healthchecks, `deploy/` as section 11 lays it out with `deploy/base/realm.json`, `skaffold.yaml`, `application.yml`, CI with the spec lint and the overlay render), then the spec skeleton (info, relative servers, `securitySchemes`, `Problem`/`FieldError`/`Reference` schemas) with the generator plugin wired, then the shared infrastructure (`SecurityConfig`, `ApiExceptionHandler` with `Problem`/`FieldError`/`notFound`/`inUse`, the optional drift-check test), then one resource at a time, referenced resources first (spec paths and schemas, migration, entity, filter, repository, service, controller implementing the generated interface, tests, README).

Done means:
1. `mvn clean verify` passes with the integration tests running, not skipped.
2. `contract/openapi.json` is edited first, spec lint passes, `info.version` is bumped, and the backend compiles against the regenerated interfaces; the spec change is part of the change.
3. Positive and negative tests; a relation change has an integration test.
4. The local API was smoke-tested with a `client_credentials` token from `<realm>-api` and the smoke data deleted.
5. README updated: changelog, API and error tables, "Connect a UI".
6. A schema change also updates the demo data seed (`data.md`, Flyway, "Demo Data Seed"), so a fresh deploy still shows records in the UI.

## 11. Deployment (Kubernetes and OpenShift target)

> This section is the Kubernetes/OpenShift adapter. The contract rules that hold on every host (same-origin `/api`, no CORS, environment-only configuration, health endpoints, direct database connection for Flyway) are in the `deploy-portability` skill; for Railway, Vercel or Neon use its references instead of the layout below.

The API and the UI are separate repos, but they deploy as one application. They share one convention, `docs/DEPLOY-CONVENTION.md`. It lives in the UI template, every repo has an identical copy, and a change goes into all copies in the same session. When the project has the file, follow it; this section is its summary. Generic patterns (overlays, probes, PVC, Compose healthchecks) are in `cloud.md`.

- **Nothing in git names a cluster, host, registry, namespace or secret value.** The same files deploy to any cluster and namespace. What differs per environment comes from an environment overlay or a Skaffold flag.
- **Layout:** `deploy/base` (plain Kubernetes: PostgreSQL, Keycloak, the API, its ConfigMap, the realm `configMapGenerator`), `deploy/overlays/{local,openshift,kubernetes}`, `deploy/environments/example` (committed) and `deploy/environments/<env>` (git-ignored). Skaffold profiles: none (local, with port forwarding), `openshift`, `kubernetes`. See `cloud.md` for the `skaffold.yaml`.
- **Names:** the stack's dependencies use the fixed Service names `postgres` and `keycloak`, which the UI repo relies on (`http://<api>:8080`, `http://keycloak:8080`). The whole application is installed into **one namespace**, API repo first, then UI repo. Each `skaffold run` and `skaffold delete` covers only its own repo's objects.
- **Labels** on every Deployment, Service, Route and Ingress: `app.kubernetes.io/name`, `app.kubernetes.io/component` (`backend`, `database`, `auth`, `frontend`) and `app.kubernetes.io/part-of` (the same in every repo). Selectors stay `app: <name>`. `app.kubernetes.io/version` is set only at deploy time (`--label app.kubernetes.io/version=$(git rev-parse --short HEAD)`).
- **OpenShift Topology** (only in `overlays/openshift`): one metadata-only patch per Deployment (`topology-<app>.yaml`). It carries `app.openshift.io/runtime` (`spring`, `postgresql`; Keycloak has no console icon, so it gets `app.openshift.io/custom-icon`), `app.openshift.io/vcs-uri`, and `app.openshift.io/connects-to` arrows from each caller to what it calls. Each repo declares only its own arrows: API → `postgres`, `keycloak`. Check a new runtime value against the console's icon list; an unknown value silently shows a generic icon.
- **Secrets:** `base` references Secrets by name only: `postgres` (`database`, `username`, `password`), `keycloak-admin` (`username`, `password`), `<api>-oidc-client` (`client-secret`), `<api>-demo-users`. A Skaffold `before` deploy hook, `deploy/ensure-secrets.sh`, creates each missing Secret in the deploy's namespace and context (`$SKAFFOLD_NAMESPACES`, `$SKAFFOLD_KUBE_CONTEXT`). Real secrets get random values (`openssl rand -hex 16`). It **never changes an existing Secret**, because PostgreSQL keeps the password of its first start. An environment that manages its own Secrets creates them first, and the hook leaves them alone.
- **One public host,** the UI's. Its nginx proxies `/api/` and `/actuator/{health,info}` to the API, and `/realms/<realm>/` and `/resources/` to Keycloak. The API may have its own Route (no `spec.host`: OpenShift generates one) for Swagger UI and machine clients. Keycloak has none (section 7).
- **Checks:** CI renders every overlay and the example environment (`kustomize build`), and a `grep` of the rendered output finds no cluster domain, registry or namespace. `localhost` may appear only in the realm's development redirect.
