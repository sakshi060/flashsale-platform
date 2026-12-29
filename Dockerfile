# ---- Stage 1: build the jar (full JDK + Maven wrapper) ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Dependencies first: this layer is reused from cache until pom.xml changes
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN bash mvnw -B -q dependency:go-offline

# Then the code; tests already ran in CI, so they are skipped here
COPY src/ src/
RUN bash mvnw -B -q package -DskipTests

# ---- Stage 2: run it (JRE only, no build tools) ----
FROM eclipse-temurin:21-jre
WORKDIR /app

# Never run as root inside the container
RUN groupadd --system app && useradd --system --gid app app
USER app

COPY --from=build /workspace/target/*.jar app.jar

# Heap sized from the container's memory limit, not the host's
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]