package cn.bridge.service.config;

import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.validation.ValidationBindHandler;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

public final class TestConfig {

    private TestConfig() {
    }

    public static BridgeProperties bridge(Map<String, String> values) {
        return bind(values, "bridge", BridgeProperties.class);
    }

    public static GatewayProperties gateway(Map<String, String> values) {
        return bind(values, "bridge.gateway", GatewayProperties.class);
    }

    public static OutboundProperties outbound(Map<String, String> values) {
        return bind(values, "bridge.outbound", OutboundProperties.class);
    }

    private static <T> T bind(Map<String, String> values, String prefix, Class<T> type) {
        try {
            StandardEnvironment env = new StandardEnvironment();
            env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
            env.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
            env.getPropertySources().addFirst(new MapPropertySource("test", new HashMap<>(values)));
            for (PropertySource<?> source : new YamlPropertySourceLoader()
                    .load("application", new ClassPathResource("application.yml"))) {
                env.getPropertySources().addLast(source);
            }
            LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
            validator.afterPropertiesSet();
            try {
                return Binder.get(env).bind(prefix, Bindable.of(type),
                        new ValidationBindHandler(validator)).get();
            } finally {
                validator.destroy();
            }
        } catch (RuntimeException bindFailure) {
            throw bindFailure;
        } catch (Exception loadFailure) {
            throw new IllegalArgumentException("Invalid test configuration", loadFailure);
        }
    }
}