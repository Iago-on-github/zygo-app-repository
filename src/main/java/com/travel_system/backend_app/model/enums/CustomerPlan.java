package com.travel_system.backend_app.model.enums;

import com.travel_system.backend_app.exceptions.BusinessRuleException;
import com.travel_system.backend_app.exceptions.DomainValidationException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.travel_system.backend_app.model.enums.BusinessErrorCode.DUPLICATE_CUSTOMER_PLAN;
import static com.travel_system.backend_app.model.enums.BusinessErrorCode.PLAN_DOWNGRADE_NOT_ALLOWED;

public enum CustomerPlan {
    LITE(150, 2, 4, 4, 8, 1, 6, 6, 1, 15, 3),
    PRO(350, 3, 6, 6, 15, 3, 10, 30, 1, 25, 5),
    ULTIMATE(500, 5, 12, 12, 30, 5, 15, 45, 3, 50, 7);

    final int maxStudents;
    final int maxAdministrators;
    final int maxDrivers;

    final int maxVehicles;
    final int maxInstitutions;

    final int maxStandardRoutes;
    final int maxStopsPerStandardRoute;
    final int maxTotalRouteStops;

    final int maxStudentsPerResponsible;

    final int maxPendingInvitations;

    final int maxHealthDocumentsPerOwner;

    /*
    * controle de notificações por plano
    * controle de painel administrativo
    * controle de comunicados (seja email ou notificação)
    * alerta de vencimentos de documentos
    * controle de manutenção de veículos
    * registros de ocorrências
    * otimizações de rota (ordenação dos pontos de parada)
    * operações em dias não úteis
    * controle de adição de documentos
    * controle de identidade visual
    * controle de notificações ao calendário (lembretes automáticos)
    * */

    CustomerPlan(int maxStudents, int maxAdministrators, int maxDrivers, int maxVehicles, int maxInstitutions, int maxStandardRoutes, int maxStopsPerStandardRoute, int maxTotalRouteStops, int maxStudentsPerResponsible, int maxPendingInvitations, int maxHealthDocumentsPerOwner) {
        this.maxStudents = maxStudents;
        this.maxAdministrators = maxAdministrators;
        this.maxDrivers = maxDrivers;
        this.maxVehicles = maxVehicles;
        this.maxInstitutions = maxInstitutions;
        this.maxStandardRoutes = maxStandardRoutes;
        this.maxStopsPerStandardRoute = maxStopsPerStandardRoute;
        this.maxTotalRouteStops = maxTotalRouteStops;
        this.maxStudentsPerResponsible = maxStudentsPerResponsible;
        this.maxPendingInvitations = maxPendingInvitations;
        this.maxHealthDocumentsPerOwner = maxHealthDocumentsPerOwner;
    }

    /*
    * realiza a validação do novo plano do customer para com o atual
    *
    * - lança exception quando o novo plano é igual ao atual
    * - lança exception quando o novo plano é MENOR do que o atual
    * */
    public void validateChangeTo(CustomerPlan requested) {
        if (requested == null) throw new DomainValidationException("O novo plano é obrigatório");

        if (requested == this) throw new BusinessRuleException(DUPLICATE_CUSTOMER_PLAN, buildErrDetailsMap(requested));

        if (requested.ordinal() < this.ordinal()) throw new BusinessRuleException(PLAN_DOWNGRADE_NOT_ALLOWED, buildErrDetailsMap(requested));
    }

    private Map<String, Object> buildErrDetailsMap(CustomerPlan requested) {
        Map<String, Object> errDetails = new HashMap<>();

        List<CustomerPlan> allowedPlans = new ArrayList<>();
        if (this == LITE) {
            allowedPlans = List.of(PRO, ULTIMATE);
        } else if (this == PRO) {
            allowedPlans = List.of(ULTIMATE);
        }

        errDetails.put("currentPlan", this);
        errDetails.put("requestedPlan", requested);
        errDetails.put("allowedPlans", allowedPlans.isEmpty() ? "Você está no plano máximo e não pode realizar um downgrade manual." : allowedPlans);

        return errDetails;
    }

    public int getMaxStudents() {
        return maxStudents;
    }

    public int getMaxAdministrators() {
        return maxAdministrators;
    }

    public int getMaxDrivers() {
        return maxDrivers;
    }

    public int getMaxVehicles() {
        return maxVehicles;
    }

    public int getMaxInstitutions() {
        return maxInstitutions;
    }

    public int getMaxStandardRoutes() {
        return maxStandardRoutes;
    }

    public int getMaxStopsPerStandardRoute() {
        return maxStopsPerStandardRoute;
    }

    public int getMaxTotalRouteStops() {
        return maxTotalRouteStops;
    }

    public int getMaxStudentsPerResponsible() {
        return maxStudentsPerResponsible;
    }

    public int getMaxPendingInvitations() {
        return maxPendingInvitations;
    }

    public int getMaxHealthDocumentsPerOwner() {
        return maxHealthDocumentsPerOwner;
    }
}
