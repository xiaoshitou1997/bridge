# RUNTIME_IMAGE 供受限网络下经镜像仓库拉取基镜像（默认标准名，见 Dockerfile.delivery）
ARG RUNTIME_IMAGE=eclipse-temurin:21-jre-jammy
FROM ${RUNTIME_IMAGE}
RUN groupadd --gid 10001 bridge && useradd --uid 10001 --gid bridge bridge
WORKDIR /app
COPY bridge-service/target/bridge-service.jar /app/bridge-service.jar
USER 10001:10001
EXPOSE 8000
ENTRYPOINT ["java", "-Xms128m", "-Xmx512m", "-jar", "/app/bridge-service.jar"]
