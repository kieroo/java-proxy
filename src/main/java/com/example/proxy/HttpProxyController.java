package com.example.proxy;

import java.net.URI;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;

import reactor.core.publisher.Mono;

@RestController
public class HttpProxyController {
    private static final String PROXY_PREFIX = "/proxy";
    private final WebClient webClient;
    private final ProxyProperties proxyProperties;

    public HttpProxyController(WebClient.Builder builder, ProxyProperties proxyProperties) {
        this.webClient = builder.build();
        this.proxyProperties = proxyProperties;
    }

    @RequestMapping(PROXY_PREFIX + "/**")
    public Mono<Void> proxy(ServerHttpRequest request, ServerHttpResponse response) {
        String upstreamPath = request.getURI().getPath().substring(PROXY_PREFIX.length());
        MultiValueMap<String, String> queryParams = request.getQueryParams();
        URI targetUri = UriComponentsBuilder.fromUriString(proxyProperties.httpBaseUrl())
                .path(upstreamPath)
                .queryParams(queryParams)
                .build(true)
                .toUri();

        HttpMethod method = request.getMethod();
        return webClient.method(method)
                .uri(targetUri)
                .headers(headers -> copyHeaders(request.getHeaders(), headers))
                .body((outputMessage, context) -> outputMessage.writeWith(request.getBody()))
                .exchangeToMono(clientResponse -> writeBackResponse(clientResponse, response));
    }

    private Mono<Void> writeBackResponse(ClientResponse clientResponse, ServerHttpResponse response) {
        response.setStatusCode(clientResponse.statusCode());
        clientResponse.headers().asHttpHeaders().forEach((name, values) -> {
            if (!HttpHeaders.TRANSFER_ENCODING.equalsIgnoreCase(name)) {
                response.getHeaders().put(name, values);
            }
        });
        return response.writeWith(clientResponse.bodyToFlux(org.springframework.core.io.buffer.DataBuffer.class));
    }

    private void copyHeaders(HttpHeaders from, HttpHeaders to) {
        from.forEach((name, values) -> {
            if (!HttpHeaders.HOST.equalsIgnoreCase(name)
                    && !HttpHeaders.CONTENT_LENGTH.equalsIgnoreCase(name)
                    && !HttpHeaders.CONNECTION.equalsIgnoreCase(name)) {
                to.addAll(name, values);
            }
        });
    }
}
