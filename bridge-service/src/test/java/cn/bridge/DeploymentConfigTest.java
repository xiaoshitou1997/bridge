package cn.bridge;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import cn.bridge.service.config.TestConfig;

import static org.assertj.core.api.Assertions.assertThat;

class DeploymentConfigTest {

    private final Path root = Paths.get(System.getProperty("basedir")).getParent();

    private String text(String path) throws Exception {
        return Files.readString(root.resolve(path), StandardCharsets.UTF_8);
    }

    @Test
    void aggregateHasCommonAndServiceModules() throws Exception {
        String pom = text("pom.xml");
        assertThat(pom).contains("<module>bridge-common</module>").contains("<module>bridge-service</module>");
        assertThat(Files.exists(root.resolve("bridge-common/pom.xml"))).isTrue();
        assertThat(Files.exists(root.resolve("docker-compose.yml"))).isFalse();
    }

    @Test
    void fiveNamesShareServiceIdentity() throws Exception {
        assertThat(text("bridge-service/pom.xml"))
                .contains("<artifactId>bridge-service</artifactId>")
                .contains("<finalName>bridge-service</finalName>");
        assertThat(text("bridge-service/src/main/resources/application.yml"))
                .contains("name: bridge-service");
        assertThat(Files.isDirectory(root.resolve("bridge-service"))).isTrue();
    }

    @Test
    void dockerfileCopiesServiceJar() throws Exception {
        assertThat(text("Dockerfile")).contains("COPY bridge-service/target/bridge-service.jar");
        assertThat(text("Dockerfile.delivery")).contains("COPY app.jar /app/bridge-service.jar");
    }

    @Test
    void envExampleKeysBindThroughProductionPlaceholders() throws Exception {
        Properties env = new Properties();
        env.load(new StringReader(text(".env.example")));
        assertThat(env.stringPropertyNames()).isEqualTo(new HashSet<>(Arrays.asList(
                "BRIDGE_SUB2API_URL", "BRIDGE_ADMIN_EMAIL", "BRIDGE_ADMIN_PASSWORD",
                "BRIDGE_FORWARD_JWT_SECRET", "BRIDGE_SUB2API_IMPERSONATION_SECRET",
                "BRIDGE_VISIBLE_MODELS", "BRIDGE_HIDE_IMAGE_MODELS",
                "BRIDGE_SUB2API_OIDC_ISSUER", "BRIDGE_AUTO_BIND", "BRIDGE_LOGTO_API_BASE_URL",
                "BRIDGE_LOGTO_TOKEN_ENDPOINT", "BRIDGE_LOGTO_CLIENT_ID", "BRIDGE_LOGTO_CLIENT_SECRET",
                "BRIDGE_LOGTO_RESOURCE", "BRIDGE_LOGTO_SCOPE")));
        Map<String, String> values = new HashMap<>();
        for (String key : env.stringPropertyNames()) {
            values.put(key, env.getProperty(key));
        }
        values.put("BRIDGE_FORWARD_JWT_SECRET", "0123456789abcdef0123456789abcdef");
        values.put("BRIDGE_SUB2API_IMPERSONATION_SECRET", "0123456789abcdef0123456789abcdef");
        assertThat(TestConfig.bridge(values).getSub2apiUrl()).isEqualTo(env.getProperty("BRIDGE_SUB2API_URL"));
    }

    @Test
    void probesAndPrometheusExposedInConfig() throws Exception {
        String yml = text("bridge-service/src/main/resources/application.yml");
        assertThat(yml).contains("probes:").contains("enabled: true")
                .contains("include: health,prometheus");
    }
}