FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN mkdir /data && chown 10001:10001 /data
COPY --from=build /build/target/heye-*.jar /app/heye.jar
USER 10001:10001
ENTRYPOINT ["java", "-Dfile.encoding=UTF-8", "-jar", "/app/heye.jar"]
