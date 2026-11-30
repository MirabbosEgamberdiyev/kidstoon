# Deployment: clean-checkout build and run

All four application images are multi-stage and build from a clean checkout. No prebuilt `app/target/*.jar`
or `*/dist` is needed (and `.dockerignore` excludes `target`, `node_modules`, `dist`, `.git`, `.env`).

## Build

The Java images (`app`, `render-worker`) need the **repository root** as build context. The UI images use
their own directory.

```bash
docker build -f deploy/Dockerfile.app           -t kidstoon-app .
docker build -f deploy/Dockerfile.render-worker -t kidstoon-render-worker .
docker build -t kidstoon-user-ui  user-ui
docker build -t kidstoon-admin-ui admin-ui
```

- Java builder: `./mvnw -B -DskipTests -pl app -am package` (poms are copied first so the Maven dependency
  layer is cached until a pom changes). Tests run in CI (`./mvnw -B verify`), not in the image build.
- UI builder: `npm ci && npm run build` on `node:20-alpine`.
- Runtime images keep the non-root user, `HEALTHCHECK`, and `exec` entrypoints.

## Run locally (docker compose)

```bash
cp .env.example .env            # adjust secrets
docker compose -f deploy/docker-compose.yml up -d --build
```

Resource limits (memory/CPU) are defined for every service in `deploy/docker-compose.yml`. The `app` heap is
75% of its 2G limit; the `render-worker` heap is 50% of its 4G limit (`JAVA_OPTS`), leaving the rest for
FFmpeg and Chromium child processes. Raise the limit and keep these ratios if you scale up.

## Trusted proxies and client IP (rate limiting)

Rate limiting keys on the client IP. `X-Forwarded-For` (XFF) is honoured only when the direct TCP peer is
inside `kidstoon.security.trusted-proxy-cidrs` (env `KIDSTOON_SECURITY_TRUSTED_PROXY_CIDRS`, compose var
`TRUSTED_PROXY_CIDRS`, Helm `config.trustedProxyCidrs`, `deploy/k8s/01-configmap.yaml`).

- Default: loopback, RFC1918, link-local and IPv6 ULA (`127.0.0.0/8,::1/128,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16,169.254.0.0/16,fe80::/10,fc00::/7`).
- XFF is walked from the right; only hops inside the trusted CIDRs are skipped; the first untrusted hop is the client.
- If the peer is untrusted, all hops are trusted, or the first untrusted hop is not an IP literal, the
  **direct peer address** is used (never the client-controlled left-most value).
- Production: narrow the list to your ingress / nginx proxy network. Every proxy that appends to XFF must be
  in the list, and nothing else should be able to reach the app port directly.
- An invalid CIDR fails application start-up.

## Validation commands

```bash
docker compose -f deploy/docker-compose.yml config -q
docker run --rm -v "$PWD/deploy/helm:/c" alpine/helm:3.15.4 lint /c/kidstoon-studio \
  --set secrets.dbPassword=x --set secrets.rabbitmqPassword=x --set secrets.storageAccessKey=x \
  --set secrets.storageSecretKey=x --set secrets.jwtSecret=x --set secrets.tokenEncryptionKey=x \
  --set secrets.tokenEncryptionKeyId=x --set secrets.geminiApiKey=x --set secrets.googleClientId=x \
  --set secrets.googleClientSecret=x
```
