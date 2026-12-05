# syntax=docker/dockerfile:1

# ---------- Etapa 1: compilar y probar ----------
# Usa una imagen con Maven y Java, asi nadie necesita instalar Java en su laptop.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY src ./src
# "package" compila y corre las pruebas: si una prueba falla, no hay imagen.
RUN --mount=type=cache,target=/root/.m2 mvn -B package

# ---------- Etapa 2: imagen final ----------
# Solo lleva el JRE y el .jar: mas pequena y sin herramientas de compilacion.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/app.jar app.jar

# El pipeline pasa aqui el commit de Git, para saber que codigo corre en cada contenedor.
ARG GIT_SHA=local
ENV GIT_SHA=$GIT_SHA

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
