package com.travel_system.backend_app.projections;

// dados pessoais das entidades de domínio (deve apenas pegar os dados que todas compartilham, pois essa view deve ser genérica

public interface PersonalEntityDataView {
    String getName();
    String getLastName();
}
