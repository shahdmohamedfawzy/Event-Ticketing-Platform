package com.team23.eventticketing.event.adapter;

import org.bson.Document;
import org.springframework.stereotype.Component;
import java.util.Map;

@Component
public class MongoDocumentAdapter {

    public Map<String, Object> adapt(Document document) {
        // Converts raw MongoDB BSON Document to a standard Map/DTO format
        return document;
    }
}