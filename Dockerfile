FROM eclipse-temurin:25-jre

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 spring \
    && useradd --system --uid 10001 --gid spring spring

WORKDIR /app

COPY --chown=spring:spring target/app.jar app.jar

USER spring:spring

EXPOSE 80 443

ENTRYPOINT ["java", "-jar", "app.jar"]