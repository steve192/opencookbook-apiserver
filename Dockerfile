FROM ibm-semeru-runtimes:open-25-jre-noble

# Curl and jq for healthchecks, pg_dump and pg_restore for backups. Postgres' client has to be of the server's
# major version: an older one refuses to dump, a newer one writes dumps the server cannot restore. Ubuntu noble ships 16.
RUN apt-get update \
  && apt-get install -y --no-install-recommends curl jq postgresql-client-16 \
  && rm -rf /var/lib/apt/lists/*

HEALTHCHECK --interval=5m --timeout=3s \
  CMD curl -m 5 --silent --fail --request GET http://localhost:8080/actuator/health | jq --exit-status -n 'inputs | if has("status") then .status=="UP" else false end' > /dev/null || exit 1

ARG JAR_FILE=target/*.jar
CMD mkdir /opencookbook
WORKDIR /opencookbook
COPY scripts/startApplication.sh .
RUN chmod +x startApplication.sh

COPY ${JAR_FILE} app.jar
EXPOSE 8080

ENV SPRING_PROFILES_ACTIVE=production

ENTRYPOINT ["/opencookbook/startApplication.sh"]
