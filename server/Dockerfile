# syntax=docker/dockerfile:1

FROM eclipse-temurin:17-jdk AS builder
WORKDIR /workspace

COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
COPY build-logic ./build-logic
COPY core/engine ./core/engine
COPY core/levelgen ./core/levelgen
COPY core/common ./core/common
COPY server ./server

RUN chmod +x ./gradlew \
    && ./gradlew :server:installDist --no-daemon --max-workers=4 -Dorg.gradle.jvmargs="-Xmx1536m -XX:MaxMetaspaceSize=512m"

FROM eclipse-temurin:17-jre-alpine AS runtime
RUN addgroup -S arrowflow && adduser -S arrowflow -G arrowflow

WORKDIR /app
COPY --from=builder /workspace/server/build/install/server /app

ENV PORT=8080
ENV HOST=0.0.0.0
EXPOSE 8080

USER arrowflow
ENTRYPOINT ["/app/bin/server"]
