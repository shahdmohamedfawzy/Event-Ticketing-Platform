package com.team23.eventticketing.event.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

@Configuration
@EnableMongoRepositories(basePackages = "com.team23.eventticketing.event.repository")
public class MongoDBConfig {
}