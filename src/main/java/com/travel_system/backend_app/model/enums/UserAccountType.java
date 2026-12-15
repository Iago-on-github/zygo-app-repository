package com.travel_system.backend_app.model.enums;

/*
* ajuda a definir o tipo explicíto da conta
* */

public enum UserAccountType {
    STUDENT("ROLE_USER"),
    DRIVER("ROLE_DRIVER"),
    ADMINISTRATOR("ROLE_ADMIN"),
    PLATFORM_ADMINISTRATOR("ROLE_PLATFORM_ADMIN"),
    RESPONSIBLE_ADULT("ROLE_RESPONSIBLE_ADULT"),
    UNASSIGNED ("ROLE_UNASSIGNED");

    private final String role;

    UserAccountType(String role) {
        this.role = role;
    }

    public String getRole() {
        return role;
    }
}
