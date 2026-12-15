package com.travel_system.backend_app.exceptions;

/*
 * lançada quando um refresh token já consumido é reapresentado fora da janela de tolerância
 *
 * estende InvalidRefreshTokenException para cair no mesmo handler (401) e com a mesma mensagem:
 * o cliente não deve conseguir diferenciar reuso de sessão expirada
 *
 * existe como classe própria apenas para o noRollbackFor, a revogação da família precisa ser persistida
 * */

public class RefreshTokenReuseDetectedException extends InvalidRefreshTokenException  {
    public RefreshTokenReuseDetectedException(String message) {
        super(message);
    }
}
