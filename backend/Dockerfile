FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests
# Unpacked, the app starts faster than from the single jar.
RUN cp target/*.jar app.jar && java -Djarmode=tools -jar app.jar extract --destination out

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app \
    && mkdir -p /app/data/uploads && chown -R app:app /app/data
COPY --from=build /build/out/ ./
# Start once at build time, with no database, so Java can record the classes it loads and
# start faster on a small server. These values are used by this step only; none is a real secret.
RUN DB_URL=jdbc:postgresql://build-only.invalid/none DB_USERNAME=build DB_PASSWORD=build \
    JWT_SECRET=build-time-value-only-not-a-real-secret \
    java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
      -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none \
      -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
      -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      -jar app.jar
# The public API documentation pages are off on a hosted server.
ENV SPRINGDOC_APIDOCS_ENABLED=false SPRINGDOC_SWAGGERUI_ENABLED=false
USER app
EXPOSE 8080
# Stopping at the first compiler level (C1) roughly halves startup on a small server. Remove that
# flag on a large, busy server.
ENTRYPOINT ["java", "-XX:SharedArchiveFile=app.jsa", "-XX:TieredStopAtLevel=1", "-jar", "app.jar"]
