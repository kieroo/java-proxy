package com.example.proxy;

import java.net.URI;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.HandlerMapping;
import org.springframework.web.reactive.handler.SimpleUrlHandlerMapping;
import org.springframework.web.reactive.socket.client.ReactorNettyWebSocketClient;
import org.springframework.web.reactive.socket.server.WebSocketHandler;
import org.springframework.web.reactive.socket.server.support.WebSocketHandlerAdapter;
import org.springframework.web.util.UriComponentsBuilder;

import reactor.core.publisher.Mono;

@Configuration
public class WebSocketProxyConfig {

    @Bean
    public HandlerMapping webSocketMapping(ProxyProperties proxyProperties) {
        WebSocketHandler proxyHandler = session -> {
            String path = session.getHandshakeInfo().getUri().getPath().substring("/ws-proxy".length());
            String query = session.getHandshakeInfo().getUri().getRawQuery();
            URI target = UriComponentsBuilder.fromUriString(proxyProperties.wsBaseUrl())
                    .path(path)
                    .query(query)
                    .build(true)
                    .toUri();

            HttpHeaders forwardedHeaders = new HttpHeaders();
            session.getHandshakeInfo().getHeaders().forEach((name, values) -> {
                if (!HttpHeaders.HOST.equalsIgnoreCase(name) && !HttpHeaders.CONNECTION.equalsIgnoreCase(name)) {
                    forwardedHeaders.put(name, values);
                }
            });

            ReactorNettyWebSocketClient client = new ReactorNettyWebSocketClient();
            return client.execute(target, forwardedHeaders, upstreamSession -> {
                Mono<Void> clientToUpstream = upstreamSession.send(session.receive().map(msg -> upstreamSession.textMessage(msg.getPayloadAsText())));
                Mono<Void> upstreamToClient = session.send(upstreamSession.receive().map(msg -> session.textMessage(msg.getPayloadAsText())));
                return Mono.when(clientToUpstream, upstreamToClient);
            });
        };

        SimpleUrlHandlerMapping mapping = new SimpleUrlHandlerMapping();
        mapping.setOrder(-1);
        mapping.setUrlMap(java.util.Map.of("/ws-proxy/**", proxyHandler));
        return mapping;
    }

    @Bean
    public WebSocketHandlerAdapter handlerAdapter() {
        return new WebSocketHandlerAdapter();
    }
}
