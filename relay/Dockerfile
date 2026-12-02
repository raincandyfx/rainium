# The Rainium relay in a container. Build the jar first (./gradlew -p relay build) or download
# rainium-relay-<version>.jar from a release into this folder as rainium-relay.jar, then:
#   docker build -t rainium-relay relay && docker run -d -p 25599:25599 -v rainium-relay:/data rainium-relay
# Put a TLS proxy (Caddy, nginx, your host's) in front so players reach it at wss://your-host/.
FROM eclipse-temurin:21-jre
WORKDIR /data
COPY rainium-relay.jar /app/rainium-relay.jar
EXPOSE 25599
CMD ["java", "-Xmx512m", "-jar", "/app/rainium-relay.jar", "/data/relay.json"]
