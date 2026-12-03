FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY . .
RUN chmod +x mvnw && ./mvnw -DskipTests package

FROM eclipse-temurin:25-jre
COPY --from=build /app/target/*.war app.war
CMD ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app.war"]