# syntax=docker/dockerfile:1
# Image du back-office : fichiers Angular servis par nginx (sans droits root).
# L'URL de Keycloak est lue au démarrage du conteneur (KEYCLOAK_URL) : la même image sert partout.
# Multi-architecture : la compilation Angular tourne sur la machine qui construit ($BUILDPLATFORM).

FROM --platform=$BUILDPLATFORM node:24-alpine AS construction
WORKDIR /src
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
RUN npm run build

FROM nginxinc/nginx-unprivileged:1.29-alpine
COPY docker/nginx.conf /etc/nginx/conf.d/default.conf
COPY docker/securite.conf /etc/nginx/snippets/securite.conf
COPY --chmod=755 docker/config.sh /docker-entrypoint.d/40-config.sh
COPY --from=construction /src/dist/back-office/browser /usr/share/nginx/html
EXPOSE 8080
