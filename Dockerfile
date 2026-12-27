FROM ibm-semeru-runtimes:open-25-jre-noble

# Curl for the healthcheck, pg_dump, pg_restore and psql for backups. Postgres' client has to be of the server's
# major version: an older one refuses to dump, a newer one writes dumps the server cannot restore. Ubuntu noble ships 16.
RUN apt-get update \
  && apt-get install -y --no-install-recommends curl postgresql-client-16 \
  && rm -rf /var/lib/apt/lists/*

# The health endpoint answers 503 when the server or its database is down. The start period leaves
# room for long migrations.
HEALTHCHECK --interval=30s --timeout=5s --start-period=5m --start-interval=2s \
  CMD curl -sf -o /dev/null http://localhost:8080/actuator/health || exit 1

ARG JAR_FILE=target/*.jar
CMD mkdir /opencookbook
WORKDIR /opencookbook
COPY scripts/startApplication.sh .
RUN chmod +x startApplication.sh

COPY ${JAR_FILE} app.jar
EXPOSE 8080

ENV SPRING_PROFILES_ACTIVE=production

ENTRYPOINT ["/opencookbook/startApplication.sh"]
