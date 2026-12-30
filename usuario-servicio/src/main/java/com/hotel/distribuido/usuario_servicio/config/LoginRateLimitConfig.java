package com.hotel.distribuido.usuario_servicio.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LoginRateLimitConfig.Propiedades.class)
public class LoginRateLimitConfig {

    @Validated
    @ConfigurationProperties(prefix = "app.security.login-rate-limit")
    public record Propiedades(@NotBlank String hmacSecret,
                              @Min(1) int pairCapacity, @NotNull Duration pairRefill,
                              @Min(1) int originCapacity, @NotNull Duration originRefill) {
        public Propiedades {
            if (pairRefill == null || pairRefill.toMillis() < 1
                    || originRefill == null || originRefill.toMillis() < 1) {
                throw new IllegalArgumentException("La reposicion de los buckets debe ser positiva en milisegundos");
            }
        }

        @Override
        public String toString() {
            return "Propiedades[hmacSecret=[OCULTO], pairCapacity=" + pairCapacity
                    + ", pairRefill=" + pairRefill + ", originCapacity=" + originCapacity
                    + ", originRefill=" + originRefill + "]";
        }
    }

    @Bean
    DefaultRedisScript<List> loginRateLimitScript() {
        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("redis/login-rate-limit.lua"));
        script.setResultType(List.class);
        return script;
    }
}
