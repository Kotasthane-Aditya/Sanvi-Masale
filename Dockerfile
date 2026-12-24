# The whole store in one image: the API, with the shop at /, admin at /admin and warehouse at
# /warehouse. This is the file to deploy when there is one server for everything (build context:
# the repository root). backend/Dockerfile builds the API alone; keep their Java steps the same.

FROM node:22-alpine AS portals
WORKDIR /apps
# STATIC_EXPORT: plain files. NEXT_PUBLIC_API_URL=/ : call the server that served the page.
ENV STATIC_EXPORT=1 NEXT_PUBLIC_API_URL=/ NEXT_PUBLIC_SHOP_URL=/ NEXT_TELEMETRY_DISABLED=1
ARG NEXT_PUBLIC_STORE_NAME="Sanvi Masale"
ENV NEXT_PUBLIC_STORE_NAME=$NEXT_PUBLIC_STORE_NAME
COPY apps/customer-portal/package.json apps/customer-portal/package-lock.json customer-portal/
RUN npm ci --prefix customer-portal
COPY apps/admin-portal/package.json apps/admin-portal/package-lock.json admin-portal/
RUN npm ci --prefix admin-portal
COPY apps/warehouse-portal/package.json apps/warehouse-portal/package-lock.json warehouse-portal/
RUN npm ci --prefix warehouse-portal
COPY apps/ ./
RUN npm run build --prefix customer-portal \
    && NEXT_PUBLIC_BASE_PATH=/admin npm run build --prefix admin-portal \
    && NEXT_PUBLIC_BASE_PATH=/warehouse npm run build --prefix warehouse-portal

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY backend/pom.xml .
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
COPY --from=portals /apps/customer-portal/out/ ./src/main/resources/static/
COPY --from=portals /apps/admin-portal/out/ ./src/main/resources/static/admin/
COPY --from=portals /apps/warehouse-portal/out/ ./src/main/resources/static/warehouse/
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
