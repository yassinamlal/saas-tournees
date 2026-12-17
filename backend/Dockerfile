# syntax=docker/dockerfile:1
# Image du backend : construite par la CI (.github/workflows/deploiement.yml).
# Les tests tournent dans backend.yml ; ici on construit seulement le JAR.
#
# Multi-architecture (linux/amd64 pour AWS, linux/arm64 pour Oracle Cloud Ampere) : le JAR est
# le même partout, donc Maven tourne sur l'architecture de la machine qui construit
# ($BUILDPLATFORM), sans émulation. L'image finale ne fait que copier : aucune commande RUN.

FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS construction
WORKDIR /src
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package \
 && java -Djarmode=tools -jar target/tournees-backend-*.jar extract --layers --launcher --destination /extrait

FROM eclipse-temurin:21-jre
WORKDIR /app
# Couches de la moins à la plus changeante : les dépendances restent en cache d'une version à l'autre
COPY --from=construction /extrait/dependencies/ ./
COPY --from=construction /extrait/spring-boot-loader/ ./
COPY --from=construction /extrait/snapshot-dependencies/ ./
COPY --from=construction /extrait/application/ ./
# Utilisateur sans droits root (numérique : pas besoin de le créer dans l'image)
USER 10001:10001
ENV HOME=/tmp
EXPOSE 8080
# La mémoire de la JVM suit la limite du conteneur
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
