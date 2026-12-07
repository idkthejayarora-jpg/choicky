# Choicky on Railway: the social API and the download page in one service.
# Built from the repository root (see railway.json). The Android app itself is
# built by GitHub Actions, not here.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew ./
COPY gradle/ gradle/
COPY core/src/main/ core/src/main/
COPY server/ server/
RUN ./gradlew -p server installDist --no-daemon --quiet

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/server/build/install/choicky-server/ /app/
COPY web/site/ /app/site/
COPY app/src/main/res/font/ /app/fonts/
ENV PORT=8080 \
    SITE_DIR=/app/site \
    FONTS_DIR=/app/fonts \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Djava.awt.headless=true"
EXPOSE 8080
CMD ["/app/bin/choicky-server"]
