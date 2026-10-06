# JIT Observatory runtime image.
#
# Multi-stage build: Maven compiles, runs Liquibase migrations worth of
# checks (the full JUnit suite, including the HTTP integration tests), and
# packages the app; the runtime stage ships only the JRE, the app jar, its
# dependency jars, and the tracked lib/ JITWatch jar.
#
# Data (SQLite + report files) lives under /app/data. Persist it with:
#   docker run -d -p 8080:8080 -v jit-observ-data:/app/data <image>
# The server binds 0.0.0.0 inside the container (see ENTRYPOINT); the default
# 127.0.0.1 loopback bind applies to bare-metal runs only.

FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY lib lib
COPY src src
RUN mvn -B verify \
 && mvn -B dependency:copy-dependencies -DoutputDirectory=/src/target/deps -Dmdep.includeScope=runtime \
 && cp target/jit-observ-*.jar target/app.jar

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/target/app.jar app.jar
COPY --from=build /src/target/deps deps
COPY --from=build /src/lib lib
VOLUME /app/data
EXPOSE 8080
ENTRYPOINT ["java", "-cp", "app.jar:deps/*:lib/*", "com.observe.ApiServer", "8080", "0.0.0.0"]
