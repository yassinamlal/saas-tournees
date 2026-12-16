# syntax=docker/dockerfile:1
# Image du backend : construite par la CI (.github/workflows/deploiement.yml).
# Les tests tournent dans backend.yml ; ici on construit seulement le JAR.

FROM maven:3.9-eclipse-temurin-21 AS construction
WORKDIR /src
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package \
 && java -Djarmode=tools -jar target/tournees-backend-*.jar extract --layers --launcher --destination /extrait

FROM eclipse-temurin:21-jre
RUN useradd --uid 10001 --no-create-home --shell /usr/sbin/nologin tournees
WORKDIR /app
# Couches de la moins à la plus changeante : les dépendances restent en cache d'une version à l'autre
COPY --from=construction /extrait/dependencies/ ./
COPY --from=construction /extrait/spring-boot-loader/ ./
COPY --from=construction /extrait/snapshot-dependencies/ ./
COPY --from=construction /extrait/application/ ./
USER 10001
EXPOSE 8080
# La mémoire de la JVM suit la limite du conteneur
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
