FROM alpine:3.22 AS build
RUN apk add --no-cache openjdk17-jdk maven
ENV JAVA_HOME=/usr/lib/jvm/java-17-openjdk
WORKDIR /src
COPY pom.xml .
COPY src src
RUN mvn -q -B package
RUN apk add --no-cache binutils
RUN jlink --add-modules java.base,java.logging,java.naming,java.security.jgss,java.management.rmi,java.net.http,java.sql,java.management,java.instrument,java.desktop,jdk.unsupported,jdk.crypto.ec --strip-debug --no-header-files --no-man-pages --compress=2 --output /opt/jre

FROM alpine:3.22
RUN apk add --no-cache libstdc++ zlib
COPY --from=build /opt/jre /opt/jre
COPY --from=build /src/target/sentiment-1.0.0.jar /app/service.jar
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["/opt/jre/bin/java","-XX:MaxRAMPercentage=60","-jar","/app/service.jar"]
