# Web image. Build from the REPOSITORY ROOT (the client is generated from contract/openapi.json):
#   docker build -f web/Dockerfile -t myaward-web .
# Static, platform-neutral, non-root nginx (web-spa-conventions Build/deploy): one origin, /api proxied to the backend,
# no backend address in the bundle. Run-time configuration is environment only:
#   BACKEND_URL          where nginx forwards /api/            (for example http://backend:8081)
#   KEYCLOAK_URL         where nginx forwards /realms/ and /resources/
#   KEYCLOAK_PUBLIC_URL  origin the browser talks to for sign-in (CSP connect-src)
# The only build-time values are the PUBLIC OIDC authority and client id (baked into the bundle by design).

FROM node:22.24.0-alpine3.24@sha256:c61d3350ca158f233d0089b94230c2225bbad04cf25d7c7b9f7dd1a113ff8a75 AS build
WORKDIR /build/web

# Lockfile layer first. Lifecycle scripts stay off through web/.npmrc (ignore-scripts=true).
COPY web/package.json web/package-lock.json web/.npmrc ./
RUN --mount=type=cache,target=/root/.npm npm ci

COPY web ./
COPY contract /build/contract

# Public values only; they are baked into the browser bundle. The authority is the public issuer the backend validates.
ARG VITE_OIDC_AUTHORITY=http://localhost:8080/realms/myaward
ARG VITE_OIDC_CLIENT_ID=myaward-ui
ENV VITE_OIDC_AUTHORITY=$VITE_OIDC_AUTHORITY \
    VITE_OIDC_CLIENT_ID=$VITE_OIDC_CLIENT_ID

RUN npm run generate && npm run build

FROM nginxinc/nginx-unprivileged:1.30.6-alpine@sha256:f5116ed4606f3eb015dd4a8e28cb9b351476dc0ad4bc6e9f93b19cec130cdf03

# Only these three variables are substituted into the template; nginx's own $variables stay untouched.
ENV NGINX_ENVSUBST_FILTER='^(BACKEND_URL|KEYCLOAK_URL|KEYCLOAK_PUBLIC_URL)$'

COPY --from=build /build/web/dist /usr/share/nginx/html
COPY web/nginx.conf.template /etc/nginx/templates/default.conf.template

# nginx-unprivileged runs as uid 101 and listens on 8080.
EXPOSE 8080
