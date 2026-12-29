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
COPY --chown=spring:spring target/app.jar /tmp/app.jar
# BuildKit can reuse identical libraries across builds. AOT checks their timestamps too.
RUN java -Djarmode=tools -jar /tmp/app.jar extract --destination /app \
    && touch -d @946684800 app.jar lib/*.jar

# Refresh the context without contacting external services or running migrations.
RUN --network=none SPRING_PROFILES_ACTIVE=training \
    SPRING_MAIL_HOST=localhost \
    SPRING_DATASOURCE_URL=jdbc:postgresql://localhost/training \
    SPRING_FLYWAY_ENABLED=false \
    SPRING_JPA_HIBERNATE_DDL_AUTO=none \
    java -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
         -Dspring.context.exit=onRefresh -XX:AOTCacheOutput=app.aot -jar app.jar \
    && test -s app.aot

FROM base
COPY --from=training /app/lib/*.jar lib/
COPY --from=training /app/app.jar /app/app.aot ./
# Verify the final classpath with a small heap before publishing.
RUN java -Xmx238m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:AOTMode=on -XX:AOTCache=app.aot --dry-run -jar app.jar
EXPOSE 80 443
ENTRYPOINT ["java", "-XX:TieredStopAtLevel=1", "-Xlog:aot=info", "-XX:AOTCache=app.aot", "-jar", "app.jar"]
