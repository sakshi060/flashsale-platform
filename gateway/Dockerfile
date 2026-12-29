# Built from the repository root (it reuses the root's Maven wrapper):
#   docker build -f gateway/Dockerfile -t flashsale-gateway .
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw ./
COPY gateway/pom.xml gateway/pom.xml
RUN bash mvnw -B -q -f gateway/pom.xml dependency:go-offline

COPY gateway/src/ gateway/src/
RUN bash mvnw -B -q -f gateway/pom.xml package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app app
USER app
COPY --from=build /workspace/gateway/target/*.jar gateway.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8000
ENTRYPOINT ["java", "-jar", "/app/gateway.jar"]