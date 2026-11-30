# ==============================================================================
# Multi-stage: builds from a clean checkout (no prebuilt dist/ required).
# Build stage: npm ci + vite build. Runtime: Nginx (non-root port 8080).
# ==============================================================================
FROM node:20-alpine AS builder
WORKDIR /build
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# ==============================================================================
# Runtime Stage: Nginx Web Server for KidsToon Creator UI (non-root port 8080)
# ==============================================================================
FROM nginx:1.27-alpine

LABEL maintainer="KidsToon Studio Engineering <dev@kidstoon.uz>"
LABEL description="KidsToon Studio User UI Web Server"

COPY security-headers.conf /etc/nginx/conf.d/security-headers.conf
COPY nginx.conf /etc/nginx/templates/default.conf.template
COPY --from=builder /build/dist /usr/share/nginx/html

ENV BACKEND_UPSTREAM=app:8080 \
    NGINX_RESOLVER=127.0.0.11 \
    NGINX_ENVSUBST_FILTER="^(BACKEND_UPSTREAM|NGINX_RESOLVER)$"

RUN touch /var/run/nginx.pid && \
    chown -R nginx:nginx /var/run/nginx.pid /var/cache/nginx /var/log/nginx /etc/nginx/conf.d /etc/nginx/templates /usr/share/nginx/html

USER nginx

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1

CMD ["nginx", "-g", "daemon off;"]
