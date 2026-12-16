package com.travel_system.backend_app.exceptions.standardError;

import java.time.Instant;
import java.util.Map;

public class ValidationError extends StandardError {

    // campo -> mensagem de validação
    private final Map<String, String> fields;

    public ValidationError(Instant timeStamp, int status, String error, String path, Map<String, String> fields) {
        super(timeStamp, status, error, path);
        this.fields = fields;
    }

    public Map<String, String> getFields() {
        return fields;
    }
}
