FROM eclipse-temurin:25-jre AS base

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 spring \
    && useradd --system --uid 10001 --gid spring spring \
    && install -d -o spring -g spring /app

WORKDIR /app
USER spring:spring

FROM base AS training
USER root
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends postgresql \
    && rm -rf /var/lib/apt/lists/*
USER spring:spring
COPY --chown=spring:spring target/app.jar /tmp/app.jar
# BuildKit can reuse identical libraries across builds. AOT checks their timestamps too.
RUN java -Djarmode=tools -jar /tmp/app.jar extract --destination /app \
    && touch -d @946684800 app.jar lib/*.jar

# Keep the production AOT bean graph, including Flyway, on an isolated throwaway database.
RUN --network=none --mount=type=tmpfs,target=/tmp \
    set -eu; \
    export PATH="$(echo /usr/lib/postgresql/*/bin):$PATH" PGDATA=/tmp/pgdata; \
    initdb -A trust --locale=C -E UTF8; \
    pg_ctl -o "-k /tmp -h 127.0.0.1" -w start; \
    trap 'pg_ctl -m fast -w stop' EXIT; \
    SPRING_PROFILES_ACTIVE=prod SPRING_MAIL_HOST=localhost \
    SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1/postgres \
    SPRING_DATASOURCE_USERNAME=spring SPRING_JPA_HIBERNATE_DDL_AUTO=none \
    java -Dspring.aot.enabled=true -Dspring.context.exit=onRefresh \
         -XX:AOTCacheOutput=app.aot -jar app.jar; \
    test -s app.aot

FROM base
COPY --from=training /app/lib/*.jar lib/
COPY --from=training /app/app.jar /app/app.aot ./
# Verify the final classpath with a small heap before publishing.
RUN java -Xmx238m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:AOTMode=on -XX:AOTCache=app.aot --dry-run -jar app.jar
ENV JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -Xms128m -Xmx384m -XX:MaxMetaspaceSize=160m -XX:ReservedCodeCacheSize=48m -Xss512k -XX:+ExitOnOutOfMemoryError"
EXPOSE 80 443
ENTRYPOINT ["java", "-Dspring.aot.enabled=true", "-XX:TieredStopAtLevel=1", "-Xlog:aot=info", "-XX:AOTCache=app.aot", "-jar", "app.jar"]
