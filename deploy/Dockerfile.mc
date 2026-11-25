FROM minio/mc:RELEASE.2024-05-09T17-04-24Z AS mc-source

FROM alpine:3.19
COPY --from=mc-source /usr/bin/mc /usr/bin/mc
RUN chmod +x /usr/bin/mc
