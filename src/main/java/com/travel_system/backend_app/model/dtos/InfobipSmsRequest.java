package com.travel_system.backend_app.model.dtos;

import java.util.List;

public record InfobipSmsRequest(List<Message> messages) {
    public record Message(String sender, List<Destination> destinations, Content content) {}
    public record Destination(String to) {}
    public record Content(String text) {}
}
