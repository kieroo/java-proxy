package com.example.proxy;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "proxy")
public record ProxyProperties(String httpBaseUrl, String wsBaseUrl) {
}
