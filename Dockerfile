# MTI Advanced MDM — multi-stage build
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -DskipTests dependency:go-offline || true
COPY src src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
# Run as non-root
RUN useradd --system --home /app --shell /usr/sbin/nologin mdm && chown mdm:mdm /app
COPY --from=build --chown=mdm:mdm /app/target/mdm-advance-1.0.0.jar app.jar
USER mdm
EXPOSE 18082
ENV PORT=18082
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/18082' || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
