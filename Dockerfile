# Build stage: compile the Java sources
FROM eclipse-temurin:23-jdk AS build
WORKDIR /app
COPY src ./src
RUN mkdir -p out && javac -d out src/com/jayesh/portfolio/*.java

# Run stage: smaller runtime image
FROM eclipse-temurin:23-jre
WORKDIR /app
COPY --from=build /app/out ./out
COPY web ./web
EXPOSE 8080
CMD ["sh", "-c", "java -cp out com.jayesh.portfolio.PortfolioServer ${PORT:-8080}"]