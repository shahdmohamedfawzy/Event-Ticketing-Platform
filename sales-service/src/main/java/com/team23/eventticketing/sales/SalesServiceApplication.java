package com.team23.eventticketing.sales;

import com.team23.eventticketing.sales.repository.AuditEventRepository;
import com.team23.eventticketing.sales.repository.PaymentAuditEventRepository;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;
import org.springframework.data.redis.repository.configuration.EnableRedisRepositories;

@SpringBootApplication
@EnableFeignClients(basePackages = "com.team23.eventticketing.contracts.feign")
@EnableJpaRepositories(
        basePackages = "com.team23.eventticketing.sales.repository",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {
                        AuditEventRepository.class,
                        PaymentAuditEventRepository.class
                }
        )
)
@EnableMongoRepositories(
        basePackageClasses = {
                AuditEventRepository.class,
                PaymentAuditEventRepository.class
        }
)
@EnableRedisRepositories(basePackages = "com.team23.eventticketing.sales.redis")
public class SalesServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(SalesServiceApplication.class, args);
    }
}
