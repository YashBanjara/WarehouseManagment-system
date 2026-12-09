# Use official lightweight Java image
FROM eclipse-temurin:17-jdk-jammy

# Set working directory inside cloud container
WORKDIR /app

# Copy all project files
COPY . .

# Compile Java code (using Linux ':' separator for classpath)
RUN javac -cp ".:lib/*" src/Database.java src/MainServer.java

# Expose port 8080
EXPOSE 8080

# Start Java Server
CMD ["java", "-cp", ".:lib/*", "src.MainServer"]
