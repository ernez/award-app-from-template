# Web image. Build from the REPOSITORY ROOT (the client is generated from contract/openapi.json). Both build arguments
# are REQUIRED and have no default; the build fails when either is empty or missing:
#   docker build -f web/Dockerfile -t myaward-web \
#     --build-arg VITE_OIDC_AUTHORITY=<public issuer URL of the realm> \
#     --build-arg VITE_OIDC_CLIENT_ID=<public client id of the web app> .
# Static, platform-neutral, non-root nginx (web-spa-conventions Build/deploy): one origin, /api proxied to the backend,
# no backend address in the bundle. Run-time configuration is environment only:
#   BACKEND_URL          where nginx forwards /api/            (for example http://backend:8081)
#   KEYCLOAK_URL         where nginx forwards /realms/ and /resources/
#   KEYCLOAK_PUBLIC_URL  origin the browser talks to for sign-in (CSP connect-src)
#   NGINX_RESOLVER       optional DNS server(s) nginx resolves the targets with; default: the name servers in the
#                        container's /etc/resolv.conf (docker-entrypoint.d/16-resolver.envsh)
# The only build-time values are the PUBLIC OIDC authority and client id (baked into the bundle by design). Both are
# REQUIRED and have no default: a silently defaulted authority would send every user to the wrong identity provider
# and the bundle could not be told apart from a correct build.

FROM node:22.24.0-alpine3.24@sha256:c61d3350ca158f233d0089b94230c2225bbad04cf25d7c7b9f7dd1a113ff8a75 AS build
WORKDIR /build/web

# Lockfile layer first. Lifecycle scripts stay off through web/.npmrc (ignore-scripts=true).
COPY web/package.json web/package-lock.json web/.npmrc ./
RUN --mount=type=cache,target=/root/.npm npm ci

COPY web ./
COPY contract /build/contract

# Public values only; they are baked into the browser bundle. The authority is the public issuer the backend validates.
# No default: the step after the ENV lines stops the build when either value is empty or missing.
ARG VITE_OIDC_AUTHORITY
ARG VITE_OIDC_CLIENT_ID
ENV VITE_OIDC_AUTHORITY=$VITE_OIDC_AUTHORITY \
    VITE_OIDC_CLIENT_ID=$VITE_OIDC_CLIENT_ID

# POSIX ${VAR:?message} stops with the message when VAR is unset or empty (Alpine sh).
RUN : "${VITE_OIDC_AUTHORITY:?VITE_OIDC_AUTHORITY is required, pass it with --build-arg VITE_OIDC_AUTHORITY=<public issuer URL>}" \
 && : "${VITE_OIDC_CLIENT_ID:?VITE_OIDC_CLIENT_ID is required, pass it with --build-arg VITE_OIDC_CLIENT_ID=<public client id>}"

RUN npm run generate && npm run build

FROM nginxinc/nginx-unprivileged:1.30.6-alpine@sha256:f5116ed4606f3eb015dd4a8e28cb9b351476dc0ad4bc6e9f93b19cec130cdf03

# Only these four variables are substituted into the template; nginx's own $variables stay untouched.
ENV NGINX_ENVSUBST_FILTER='^(BACKEND_URL|KEYCLOAK_URL|KEYCLOAK_PUBLIC_URL|NGINX_RESOLVER)$'

COPY --from=build /build/web/dist /usr/share/nginx/html
COPY web/nginx.conf.template /etc/nginx/templates/default.conf.template
# Sourced by the entrypoint before the template step; picks the DNS resolver for the proxy targets.
COPY --chmod=0755 web/docker-entrypoint.d/16-resolver.envsh /docker-entrypoint.d/16-resolver.envsh

# nginx-unprivileged runs as uid 101 and listens on 8080.
EXPOSE 8080
