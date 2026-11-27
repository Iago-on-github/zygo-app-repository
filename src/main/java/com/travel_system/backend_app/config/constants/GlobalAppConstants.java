package com.travel_system.backend_app.config.constants;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

public class GlobalAppConstants {

    public GlobalAppConstants() {
        throw new UnsupportedOperationException("Não é possível instanciar uma classe de constantes");
    }

    // ## routestop monitoring
    public static final double MONITORING_THRESHOLD = 4.0;
    public static final double APPROACHING_THRESHOLD = 1.5;
    public static final double REACHED_THRESHOLD = 50.0;

    // ## location
    public static final double AUTO_DISCONNECT_DISTANCE_METERS = 350.0;
    public static final double AUTO_CONNECTED_DISTANCE_METERS = 50.0;
    public static final long AUTO_DISCONNECT_TIME = TimeUnit.MINUTES.toMillis(5);

    // ## route
    public static final double TOLERANCE_DISTANCE = 50.0;
    public static final double EARTH_RADIUS_METERS = 6371000;

    public static final int TOTAL_ROUTE_STOP_POINTS_PER_STUDENT = 6;

    // limite de entidades cadastradas no sistema
    public static final int ADMINISTRATOR_RECORD_LIMIT = 2;
    public static final int DRIVER_RECORD_LIMIT = 4;
    public static final int STUDENT_RECORD_LIMIT = 50;

    // invites
    public static final Duration INVITE_EXPIRES_AT = Duration.ofDays(1);

    // inactivation
    public static final long DAYS_UNTIL_INACTIVITY_LIMIT = 90; // usado como base no cálculo com lastActivityAt para definir o dia de bloqueio por inatividade
    public static final long DAYS_UNTIL_ANONYMIZATION_LIMIT = 30; // usado como base no cálculo com inactivityAt para definir o dia anonimação da conta
    public static final long DAYS_UNTIL_UNASSIGNED_REMOVAL_LIMIT = 90; // usado como base para realizar a desativação de uma conta unassigned
    public static final long REMINDER_DAYS_BEFORE = 3; // usado como parâmetro para envios de notificações e emails X dias antes da ação de fato acontecer

    // registration
    public static final int RESUBMIT_AFTER_REJECTION_DAYS = 7; // dias para reenviar a renovação após a rejeição (apenas depois de esgotada a carência)
}
