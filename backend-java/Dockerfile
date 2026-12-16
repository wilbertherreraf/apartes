# ==========================================
# ETAPA 1: Compilación (Build) con Maven
# ==========================================
FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

# 1. Copiamos solo el pom.xml y descargamos dependencias.
# Docker cacheará esta capa si no modificas tus dependencias, acelerando futuros deploys.
COPY pom.xml .
RUN mvn dependency:go-offline -B

# 2. Copiamos el código fuente y empaquetamos el JAR omitiendo tests
COPY src ./src
RUN mvn clean package -DskipTests -B

# ==========================================
# ETAPA 2: Ejecución (Runtime) ligero
# ==========================================
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Seguridad: crear y usar un usuario sin privilegios de root
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring

# Copiamos el JAR compilado desde la etapa anterior
COPY --from=build /app/target/*.jar app.jar

# Render inyecta la variable de entorno PORT dinámicamente (por defecto 10000)
EXPOSE 8080

# Ajuste estricto de memoria para no superar los 512MB totales del contenedor:
# -Xmx350m: Tope máximo de Heap (deja ~162MB libres para Metaspace, hilos y sistema operativo)
# -XX:MaxMetaspaceSize=96m: Limita la memoria de clases cargadas de Spring
# -XX:+UseSerialGC: Recolector de basura de bajo consumo de CPU/RAM (ideal para 0.1 vCPU)
ENTRYPOINT ["java", \
  "-Xmx350m", \
  "-Xms128m", \
  "-XX:MaxMetaspaceSize=96m", \
  "-XX:+UseSerialGC", \
  "-Dserver.port=${PORT:8080}", \
  "-jar", "app.jar"]