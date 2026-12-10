# syntax=docker/dockerfile:1

# --- Build: compile with the Gradle wrapper on a JDK 25 ---
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
# Wrapper and build scripts first, so Gradle and the libraries are cached between builds.
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN sh ./gradlew --no-daemon --console=plain dependencies > /dev/null
COPY src src
RUN sh ./gradlew --no-daemon --console=plain installDist

# --- Run: only a JRE, the app and the frontend ---
FROM eclipse-temurin:25-jre
RUN useradd --system --create-home app && mkdir /data /rides && chown app /data
COPY --from=build /src/build/install/ftp-calc /app
COPY frontend /app/frontend

# athletes/ and athletes.txt live in /data (mount a folder or volume there). Training files are
# read from the folder each athlete chooses; compose.yaml mounts them read-only at /rides.
WORKDIR /data
VOLUME /data
ENV BTB_BIND_ADDRESS=0.0.0.0 \
    BTB_FRONTEND_DIR=/app/frontend
USER app
EXPOSE 8080
ENTRYPOINT ["/app/bin/ftp-calc"]
CMD ["8080"]
