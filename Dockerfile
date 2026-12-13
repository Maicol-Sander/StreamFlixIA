FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY src ./src
RUN javac -d bin src/streamflix/*.java
CMD ["java", "-Xmx300m", "-cp", "bin", "streamflix.Main"]
