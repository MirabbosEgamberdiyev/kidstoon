FROM alpine:3.19
RUN apk add --no-cache curl && \
    curl -sS https://dl.min.io/client/mc/release/linux-amd64/mc -o /usr/bin/mc && \
    chmod +x /usr/bin/mc
