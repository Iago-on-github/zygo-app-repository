package com.travel_system.backend_app.events;


import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.Channel;

import java.time.Duration;
import java.util.UUID;

// evento para recuperação de senha
// obs: o código só é carregado em memória
public record PasswordRecoveryEvent(UUID userAccountId, Channel channel, String destination, String code, Duration totalCodeTtl) {
}
