package com.travel_system.backend_app.interfaces;

// interface responsável por fornecer os métodos de ação

public interface SmsSenderInterface {

    void send(String toE164, String message);
}
