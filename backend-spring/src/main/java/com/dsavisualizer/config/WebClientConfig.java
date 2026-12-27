package com.dsavisualizer.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/** HTTP client preconfigured for calls to the Node AI service. */
@Configuration
public class WebClientConfig {

    @Bean
    public RestClient nodeAiRestClient(
            @Value("${app.node-ai.base-url}") String baseUrl,
            @Value("${app.node-ai.service-secret}") String serviceSecret,
            @Value("${app.node-ai.connect-timeout}") Duration connectTimeout,
            @Value("${app.node-ai.read-timeout}") Duration readTimeout) {

        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory);

        // Must equal SERVICE_SECRET in backend-node; blank disables the check in development
        if (StringUtils.hasText(serviceSecret)) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + serviceSecret);
        }

        return builder.build();
    }
}
