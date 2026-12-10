# syntax=docker/dockerfile:1.7
FROM maven:3.9-eclipse-temurin-21@sha256:99e61abcff91a9b1333463bd8451fb18495d6eba9250ac66a338b518f8278320 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
COPY docker/Healthcheck.java ./docker/Healthcheck.java
RUN --mount=type=cache,id=vetmanager-maven,target=/root/.m2 mvn -B -ntp package
RUN javac --release 21 -d /healthcheck docker/Healthcheck.java

FROM eclipse-temurin:21-jre-noble@sha256:0eda5830ed7b669abc246a8dc520ea8a23cab06f9a8d4b6964109e2f2394e46f
RUN groupadd --system --gid 10001 vet && useradd --system --uid 10001 --gid 10001 --home-dir /app vet
WORKDIR /app
COPY --from=build --chown=10001:10001 /build/target/vetmanager-backend-0.1.0-SNAPSHOT.jar /app/app.jar
COPY --from=build --chown=10001:10001 /healthcheck /opt/healthcheck
COPY --chown=10001:10001 --chmod=0555 docker/entrypoint.sh /app/entrypoint.sh
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=55 -XX:MaxMetaspaceSize=192m -XX:+ExitOnOutOfMemoryError -Duser.timezone=UTC"
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=6s --start-period=120s --retries=5 CMD ["java","-Xms8m","-Xmx32m","-XX:MaxMetaspaceSize=48m","-cp","/opt/healthcheck","Healthcheck"]
ENTRYPOINT ["/app/entrypoint.sh"]
CMD ["server"]
