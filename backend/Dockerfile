# Backend image. Build from the REPOSITORY ROOT (the spec-first build reads contract/openapi.json):
#   docker build -f backend/Dockerfile -t myaward-backend .
# Platform-neutral (deploy-portability): one image for every environment, configuration only from environment
# variables at run time (PORT, DB_URL, DB_USERNAME, DB_PASSWORD, OIDC_ISSUER, JWK_SET_URI, OIDC_AUDIENCE,
# KEYCLOAK_ADMIN_URL, KEYCLOAK_REALM, KEYCLOAK_ADMIN_CLIENT_ID, KEYCLOAK_ADMIN_CLIENT_SECRET, MYAWARD_BOOTSTRAP_*).
# No secret, no host name and no .env file is baked in. Base images are pinned to an exact tag and digest.

FROM eclipse-temurin:21.0.13_9-jdk-noble@sha256:bc12ebd88ffa6dda0092940e179365b05aef8d813b867f9df5a1f168c9a44feb AS build
WORKDIR /build/backend

# The Maven wrapper downloads the .zip only when `unzip` exists and otherwise falls back to the .tar.gz, whose SHA-256
# differs from the distributionSha256Sum pinned for the .zip in .mvn/wrapper/maven-wrapper.properties: without unzip the
# checksum check fails ("Failed to validate Maven distribution SHA-256"). unzip keeps the pin valid on every platform.
RUN apt-get update \
    && apt-get install -y --no-install-recommends unzip \
    && rm -rf /var/lib/apt/lists/*

# Dependency layer first: only the files that decide the dependency set.
COPY backend/pom.xml ./
COPY backend/mvnw ./
COPY backend/.mvn ./.mvn
# The pom reads ../contract/openapi.json (generator input), so the stage mirrors the repository layout.
COPY contract /build/contract
# src/test is needed too: the pom also generates from a probe contract under src/test/resources and compiles the tests
# (tests are skipped below, test compilation is not).
COPY backend/src ./src

# Spec validation and Spring interface generation still run in `package`. Tests run in CI: they need Docker
# (Testcontainers), which an image build does not have. JaCoCo is skipped together with them.
RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw -B -ntp -DskipTests -Djacoco.skip=true package \
    && cp target/myaward-*.jar /build/app.jar

FROM eclipse-temurin:21.0.13_9-jre-noble@sha256:b4f9d2a0bc273417cf5219b7b832bbf0493ed500b7b57d5001d9f83374659060

# Numeric non-root user so orchestrators can enforce runAsNonRoot.
RUN groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid 10001 --no-create-home --shell /usr/sbin/nologin app
WORKDIR /app
COPY --from=build --chown=10001:10001 /build/app.jar /app/app.jar

USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
