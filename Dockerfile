# Smart City backend (Javalin) as a container image, used for the cloud deployment (see README: "Cloud deployment").
# The image only holds the application. The databases are NOT in a container: they are managed cloud services
# (PostgreSQL, MongoDB Atlas, Neo4j AuraDB) and the app reaches them through environment variables.
#
#   docker build -t smart-city-api .
#   docker run --env-file deploy/.env -p 7070:7070 smart-city-api

# --- Build stage: compiles the project into the shaded jar target/app.jar ---------------------------------------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# Copy the pom first so the dependency download is cached until the pom changes.
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline

COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -DskipTests package

# --- Run stage: only the JRE and the jar ------------------------------------------------------------------------
FROM eclipse-temurin:17-jre
WORKDIR /app

# Do not run as root.
RUN useradd --system --no-create-home smartcity
COPY --from=build /build/target/app.jar app.jar
USER smartcity

# Javalin listens on 7070 (hard-coded in app.Main). DEPLOYED=true makes Hibernate read the database settings from
# environment variables instead of config.properties.
ENV DEPLOYED=true
EXPOSE 7070

ENTRYPOINT ["java", "-jar", "app.jar"]
