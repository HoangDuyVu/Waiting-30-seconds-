# One container: the React build is served by Spring Boot as static files, the API lives under /api.
#   docker build -t dung30s .
#   docker run -p 8787:8787 -v dung30s-data:/app/data -e ANTHROPIC_API_KEY=... dung30s

FROM node:22-alpine AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk AS api
WORKDIR /src
COPY backend/ ./
COPY --from=web /web/dist/ src/main/resources/static/
RUN chmod +x gradlew && ./gradlew bootJar --no-daemon -q --console=plain

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=api /src/build/libs/*.jar app.jar
# H2 file database lives here unless DATABASE_URL points at PostgreSQL.
VOLUME /app/data
# PUBLIC_DEPLOY: the app refuses to start without its own JWT_SECRET and ADMIN_EMAILS (see StartupChecks).
ENV PORT=8787 JAVA_OPTS="-Xmx384m -XX:+UseSerialGC" PUBLIC_DEPLOY=true
EXPOSE 8787
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
