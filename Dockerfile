# Build stage: compiles the project and builds the distribution
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Copy Gradle wrapper and build configuration first for layer caching
COPY gradlew settings.gradle build.gradle ./
COPY gradle/ gradle/

# Fix Windows CRLF line endings and ensure execute permission on gradlew
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew

# Pre-download dependencies so source code changes reuse this cached layer
RUN ./gradlew dependencies --no-daemon

# Copy source code and build the distribution without running tests
COPY src/ src/
RUN ./gradlew installDist -x test --no-daemon

# Runtime stage: minimal JRE image running as a non-root user
FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app

# Create a non-root user and group
RUN groupadd --system app && useradd --system --gid app app

# Create /data directory owned by the non-root user for SQLite storage
RUN mkdir -p /data && chown app:app /data

# Copy only the built application from the build stage
COPY --from=build --chown=app:app /workspace/build/install/library /app

# Default environment configuration for container execution
ENV DB_PATH=/data/database.db
ENV GRPC_BIND_HOST=0.0.0.0

EXPOSE 7070 50051

USER app

# Exec form ensures SIGTERM reaches the JVM so shutdown hooks execute
ENTRYPOINT ["/app/bin/library"]