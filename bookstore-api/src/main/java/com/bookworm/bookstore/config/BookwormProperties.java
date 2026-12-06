package com.bookworm.bookstore.config;

import com.bookworm.bookstore.security.JwtProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/** {@code bookworm.*} settings (application.properties). */
@ConfigurationProperties("bookworm")
public record BookwormProperties(@DefaultValue("Asia/Kolkata") String timezone,
                                 @DefaultValue Security security,
                                 @DefaultValue Cors cors) {

    public record Security(@DefaultValue JwtProperties jwt) {
    }

    public record Cors(@DefaultValue({}) List<String> allowedOrigins) {
    }
}
