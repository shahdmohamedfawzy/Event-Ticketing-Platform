package com.team23.eventticketing.booking.config;

import feign.RequestInterceptor;
import feign.Response;
import feign.codec.ErrorDecoder;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Configuration
public class FeignErrorHandlingConfig {

    @Bean
    public ErrorDecoder bookingFeignErrorDecoder() {
        ErrorDecoder defaultDecoder = new ErrorDecoder.Default();
        return (methodKey, response) -> {
            HttpStatus status = HttpStatus.resolve(response.status());
            if (status == null) {
                return defaultDecoder.decode(methodKey, response);
            }
            if (status.is4xxClientError() || status.is5xxServerError()) {
                return new ResponseStatusException(status, feignMessage(methodKey, response));
            }
            return defaultDecoder.decode(methodKey, response);
        };
    }

    private String feignMessage(String methodKey, Response response) {
        return "Feign call failed: " + methodKey + " returned HTTP " + response.status();
    }
}
