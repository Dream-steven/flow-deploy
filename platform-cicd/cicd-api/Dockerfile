FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/cicd-api-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java","-Xmx256m","-XX:MaxMetaspaceSize=160m","-jar","app.jar","--cicd.log.work-dir=/data"]
