package com.demo.employee.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import reactor.netty.http.client.HttpClient;
import io.netty.channel.ChannelOption;
import java.time.Duration;

@Configuration // Declares reusable HTTP client beans for the Employee Service.
public class HttpClientConfig {

    @Bean // Makes a RestTemplate instance available for dependency injection.
    @LoadBalanced // Resolves service IDs such as http://department-service through Spring Cloud LoadBalancer.
    public RestTemplate restTemplate() {
        return new RestTemplate(requestFactory());
    }

    @Bean // Makes a WebClient builder available for dependency injection.
    @LoadBalanced // Enables Eureka-based service-name resolution for WebClient.
    public WebClient.Builder webClientBuilder() {
        HttpClient client = HttpClient.create().option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 3000)
                .responseTimeout(Duration.ofSeconds(3));
        return WebClient.builder().clientConnector(new ReactorClientHttpConnector(client));
    }

    @Bean // Makes a RestClient builder available for dependency injection.
    @LoadBalanced // Enables service-name resolution for RestClient calls.
    public RestClient.Builder restClientBuilder() {
        return RestClient.builder().requestFactory(requestFactory());
    }

    private SimpleClientHttpRequestFactory requestFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(3000);
        return factory;
    }
}
