package studying.market.gateway.routing.controller;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Hidden
@RestController
public class MarketProxyController {
    private static final List<String> REQUEST_HEADERS = List.of(
            "X-User-Id", HttpHeaders.ACCEPT, HttpHeaders.CONTENT_TYPE);
    private static final List<String> RESPONSE_HEADERS = List.of(
            HttpHeaders.CONTENT_TYPE, HttpHeaders.LOCATION, HttpHeaders.ALLOW, HttpHeaders.RETRY_AFTER);

    private final RestClient client;
    private final String ordersBaseUrl;
    private final String paymentsBaseUrl;

    public MarketProxyController(
            RestClient.Builder builder,
            @Value("${market.routing.orders-base-url}") String ordersBaseUrl,
            @Value("${market.routing.payments-base-url}") String paymentsBaseUrl) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.client = builder.requestFactory(requestFactory).build();
        this.ordersBaseUrl = withoutTrailingSlash(ordersBaseUrl);
        this.paymentsBaseUrl = withoutTrailingSlash(paymentsBaseUrl);
    }

    @RequestMapping(path = {"/api/accounts", "/api/accounts/**"}, method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<byte[]> accounts(HttpServletRequest request, @RequestBody(required = false) byte[] body) {
        return forward(paymentsBaseUrl, request, body);
    }

    @RequestMapping(path = {"/api/orders", "/api/orders/**"}, method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<byte[]> orders(HttpServletRequest request, @RequestBody(required = false) byte[] body) {
        return forward(ordersBaseUrl, request, body);
    }

    private ResponseEntity<byte[]> forward(String baseUrl, HttpServletRequest request, byte[] body) {
        String path = request.getRequestURI();
        String query = request.getQueryString();
        URI uri = URI.create(baseUrl + path + (query == null ? "" : "?" + query));
        var upstream = client.method(HttpMethod.valueOf(request.getMethod()))
                .uri(uri)
                .headers(headers -> REQUEST_HEADERS.forEach(name ->
                        headers.addAll(name, Collections.list(request.getHeaders(name)))));
        if (body != null) {
            upstream.body(body);
        }

        try {
            return upstream.exchange((sent, received) -> {
                var responseHeaders = new HttpHeaders();
                for (String name : RESPONSE_HEADERS) {
                    List<String> values = received.getHeaders().get(name);
                    if (values != null) {
                        responseHeaders.put(name, new ArrayList<>(values));
                    }
                }
                return new ResponseEntity<>(
                        received.getBody().readAllBytes(), responseHeaders, received.getStatusCode());
            });
        } catch (ResourceAccessException exception) {
            if (exception.contains(HttpTimeoutException.class)) {
                throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "Upstream response timed out", exception);
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Upstream service is unavailable", exception);
        }
    }

    private static String withoutTrailingSlash(String baseUrl) {
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
}
