FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B package -DskipTests

FROM eclipse-temurin:25-jre
RUN useradd --system --no-create-home app && install -d -o app -g app /data/uploads
WORKDIR /app
COPY --from=build /build/target/portal-0.0.1-SNAPSHOT.jar portal.jar
USER app
ENV SERVER_ADDRESS=0.0.0.0 PORTAL_STORAGE_LOCATION=/data/uploads
VOLUME /data/uploads
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "portal.jar"]
