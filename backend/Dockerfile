FROM eclipse-temurin:25-jdk AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY config config
COPY src src
# CI runs the tests and the style checks before this image is built.
# The cache mount keeps the downloaded dependencies between builds.
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw --batch-mode --no-transfer-progress package -DskipTests \
      -Dspotless.check.skip -Dcheckstyle.skip -Djacoco.skip \
    && java -Djarmode=tools -jar target/triage-ai.jar extract --layers --destination extracted

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "triage-ai.jar"]
