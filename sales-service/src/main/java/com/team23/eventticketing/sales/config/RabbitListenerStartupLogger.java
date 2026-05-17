package com.team23.eventticketing.sales.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitListenerStartupLogger {

    private static final Logger log = LoggerFactory.getLogger(RabbitListenerStartupLogger.class);

    @Bean
    public ApplicationRunner logRabbitListeners(RabbitListenerEndpointRegistry registry) {
        return args -> registry.getListenerContainers().forEach(container ->
                log.info("Rabbit listener started: running={}",
                        container.isRunning())
        );
    }
}
