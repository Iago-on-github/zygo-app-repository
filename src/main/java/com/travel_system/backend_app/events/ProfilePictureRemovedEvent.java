package com.travel_system.backend_app.events;

/*
* responsável por apagar a foto do perfil em after commit
* */

public record ProfilePictureRemovedEvent(String key) {
}
