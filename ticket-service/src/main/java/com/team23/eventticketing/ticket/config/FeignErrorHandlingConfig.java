package com.team23.eventticketing.ticket.config;

import feign.Response;
import feign.RetryableException;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Configuration
public class FeignErrorHandlingConfig {

    @Bean
    public ErrorDecoder feignErrorDecoder() {
        return (methodKey, response) -> {
            String message = "Feign call failed for " + methodKey + " with status " + response.status();

            if (response.status() == 404) {
                return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
            }

            if (response.status() >= 500 && response.status() < 600) {
                return retryableException(response, message);
            }

            return new ResponseStatusException(HttpStatus.BAD_GATEWAY, message);
        };
    }

    @Bean
    public Retryer feignRetryer() {
        return new Retryer.Default(100, 1000, 3);
    }

    private RetryableException retryableException(Response response, String message) {
        return new RetryableException(
                response.status(),
                message,
                response.request().httpMethod(),
                (Long) null,
                response.request()
        );
    }
}
