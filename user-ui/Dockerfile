# ==============================================================================
# Runtime Stage: Nginx Web Server for KidsToon Creator UI
# ==============================================================================
FROM nginx:1.27-alpine

LABEL maintainer="KidsToon Studio Engineering <dev@kidstoon.uz>"
LABEL description="KidsToon Studio User UI Web Server"

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY dist /usr/share/nginx/html

RUN touch /var/run/nginx.pid && \
    chown -R nginx:nginx /var/run/nginx.pid /var/cache/nginx /var/log/nginx /usr/share/nginx/html

USER nginx

EXPOSE 80

HEALTHCHECK --interval=15s --timeout=5s --retries=3 \
  CMD wget -qO- http://localhost/healthz || exit 1

CMD ["nginx", "-g", "daemon off;"]
