package com.team23.eventticketing.booking.config;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;

@Configuration
public class MongoConfig {

    private static final Logger log = LoggerFactory.getLogger(MongoConfig.class);

    @Value("${spring.data.mongodb.uri:}")
    private String mongoUri;

    @PostConstruct
    void announce() {
        log.info("MongoConfig loaded. spring.data.mongodb.uri resolved to {}",
                mongoUri == null || mongoUri.isBlank()
                        ? "(empty — will fail bean creation)"
                        : redactCredentials(mongoUri));
    }

    @Bean
    @Primary
    public MongoClient mongoClient() {
        if (mongoUri == null || mongoUri.isBlank()) {
            throw new IllegalStateException(
                    "spring.data.mongodb.uri is empty. Set SPRING_DATA_MONGODB_URI or "
                            + "spring.data.mongodb.uri in application.yml.");
        }
        ConnectionString cs = new ConnectionString(mongoUri);
        MongoClientSettings settings = MongoClientSettings.builder()
                .applyConnectionString(cs)
                .build();
        log.info("Mongo connecting hosts={} db={} hasCredential={}",
                cs.getHosts(), cs.getDatabase(), settings.getCredential() != null);
        return MongoClients.create(settings);
    }

    @Bean
    @Primary
    public MongoDatabaseFactory mongoDatabaseFactory(MongoClient client) {
        ConnectionString cs = new ConnectionString(mongoUri);
        String db = cs.getDatabase() != null ? cs.getDatabase() : "eventticketingmongo";
        return new SimpleMongoClientDatabaseFactory(client, db);
    }

    @Bean
    @Primary
    public MongoTemplate mongoTemplate(MongoDatabaseFactory factory) {
        return new MongoTemplate(factory);
    }

    private static String redactCredentials(String uri) {
        // mongodb://user:pass@host:port/db → mongodb://***:***@host:port/db
        return uri.replaceAll("(mongodb(?:\\+srv)?://)([^:]+):([^@]+)@", "$1***:***@");
    }
}
