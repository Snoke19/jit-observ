# JIT Observatory runtime image.
#
# Multi-stage build: Maven compiles, runs Liquibase migrations worth of
# checks (the full JUnit suite, including the HTTP integration tests), and
# packages the app; the runtime stage ships the JDK (for jdk.jdeps/javap), the app jar, its
# dependency jars, and the tracked lib/ JITWatch jar.
#
# Data (SQLite + report files) lives under /app/data. Persist it with:
#   docker run -d -p 127.0.0.1:8080:8080 -v jit-observ-data:/app/data <image>
# The API has no authentication or authorization. Publish only on host loopback
# for local use. It binds 0.0.0.0 inside the container so Docker can route traffic;
# that container bind does not restrict which host interfaces publish the port.

FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY lib lib
COPY src src
RUN mvn -B verify \
 && mvn -B dependency:copy-dependencies -DoutputDirectory=/src/target/deps -Dmdep.includeScope=runtime \
 && cp target/jit-observ-*.jar target/app.jar

FROM eclipse-temurin:17-jdk
WORKDIR /app
COPY --from=build /src/target/app.jar app.jar
COPY --from=build /src/target/deps deps
COPY --from=build /src/lib lib
VOLUME /app/data
EXPOSE 8080
ENTRYPOINT ["java", "--add-exports", "jdk.jdeps/com.sun.tools.javap=ALL-UNNAMED", "-cp", "app.jar:deps/*:lib/*", "com.observe.ApiServer", "8080", "0.0.0.0"]
