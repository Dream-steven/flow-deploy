FROM maven:3.9-eclipse-temurin-17
WORKDIR /app
COPY target/cicd-worker-*.jar app.jar
ENTRYPOINT ["java","-Xmx256m","-XX:MaxMetaspaceSize=160m","-jar","app.jar","--cicd.worker.work-dir=/data"]
