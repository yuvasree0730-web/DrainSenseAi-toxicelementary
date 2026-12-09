FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/drainsense-ai-1.0.0-jar-with-dependencies.jar app.jar
COPY docs ./docs
ENV PORT=8081
ENV DB_PATH=/var/data/drainsense.db
EXPOSE 8081
CMD ["java","-jar","app.jar"]
