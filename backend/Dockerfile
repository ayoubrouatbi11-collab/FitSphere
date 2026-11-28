# ==============================================================================
# FitSphere backend — container image for hosts that run Docker (Render, Koyeb,
# Fly.io, a VPS...). Local development does not need Docker: build the WAR with
# Maven and drop it into your own Tomcat 10.1 (see README.md).
#
# Build from the REPOSITORY ROOT so the database scripts can be included:
#   docker build -f backend/Dockerfile -t fitsphere-backend .
#   docker run -p 8080:8080 -e DB_URL=... -e DB_USERNAME=... -e DB_PASSWORD=... fitsphere-backend
#
# The API is then served at http://localhost:8080/fitsphere/api
# ==============================================================================

# ---- Stage 1: build fitsphere.war with Maven (Java 17) ------------------------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY backend/pom.xml .
COPY backend/src ./src
RUN mvn -B -q clean package

# ---- Stage 2: Apache Tomcat 10.1 (Jakarta Servlet 6.0) on Java 17 --------------
FROM tomcat:10.1-jdk17

# Deployed as fitsphere.war, so the context path is /fitsphere as in docs/API_CONTRACT.md.
COPY --from=build /build/target/fitsphere.war /usr/local/tomcat/webapps/fitsphere.war

# schema.sql and seed.sql, used only when DB_AUTO_INIT=true (docs/DEPLOYMENT.md).
COPY database/ /opt/fitsphere/database/

# Behind the host's HTTPS proxy: trust X-Forwarded-Proto so Tomcat knows the
# original request was HTTPS and marks the session cookie as Secure.
RUN sed -i 's|</Host>|  <Valve className="org.apache.catalina.valves.RemoteIpValve" remoteIpHeader="X-Forwarded-For" protocolHeader="X-Forwarded-Proto" internalProxies=".*" />\n      </Host>|' /usr/local/tomcat/conf/server.xml

# Modest heap so the app fits in a 512 MB free instance.
ENV JAVA_OPTS="-Xms64m -Xmx256m -XX:+UseSerialGC -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

# Hosting platforms pass the port to listen on in $PORT (Render uses 10000).
# Tomcat's connector is switched to it at start; without $PORT it stays on 8080.
CMD ["sh", "-c", "sed -i \"s/port=\\\"8080\\\"/port=\\\"${PORT:-8080}\\\"/\" /usr/local/tomcat/conf/server.xml && exec catalina.sh run"]
