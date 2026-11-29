FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY backend/pom.xml backend/pom.xml
COPY backend/src backend/src
WORKDIR /workspace/backend
RUN mvn -B -DskipTests package

FROM eclipse-temurin:17-jre-alpine AS runtime
WORKDIR /app
RUN addgroup -S bidglass && adduser -S -G bidglass -u 10001 bidglass \
    && mkdir -p /app/data /app/reference/seed \
    && chown -R bidglass:bidglass /app
COPY --from=build --chown=bidglass:bidglass /workspace/backend/target/bidglass-backend-0.0.1-SNAPSHOT.jar /app/app.jar
COPY --chown=bidglass:bidglass reference/seed/users.json /app/reference/seed/users.json
COPY --chown=bidglass:bidglass reference/seed/auctions.json /app/reference/seed/auctions.json
EXPOSE 8080
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/app.jar"]