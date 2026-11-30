package com.travel_system.backend_app.resolvers;

import com.travel_system.backend_app.model.Student;
import com.travel_system.backend_app.model.dtos.MinorResponsibleContact;
import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.OwnerType;
import com.travel_system.backend_app.repository.DriverRepository;
import com.travel_system.backend_app.repository.StudentRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/*
* utilizado para resolver as notificações e envios de email
*
* abrange admins, dono, responsável
* */

@Component
public class OwnerRecipientResolver {

    private final DriverRepository driverRepository;
    private final StudentRepository studentRepository;

    private final UserProfileResolver userProfileResolver;

    public OwnerRecipientResolver(DriverRepository driverRepository, StudentRepository studentRepository, UserProfileResolver userProfileResolver) {
        this.driverRepository = driverRepository;
        this.studentRepository = studentRepository;
        this.userProfileResolver = userProfileResolver;
    }

    // usados nas notificações para mandar aos users corretos
    @Transactional(readOnly = true)
    public List<UUID> resolve(OwnerBuilt owner) {
        if (owner.type() == OwnerType.DRIVER) {
            return driverRepository.findUserAccountIdById(owner.id())
                    .map(List::of)
                    .orElse(List.of());
        }

        Student student = studentRepository.findById(owner.id()).orElse(null);
        if (student == null) {
            return List.of();
        }

        // aluno menor: notifica os responsáveis vinculados
        if (userProfileResolver.isMinor(student.getBirthdate())) {
            return studentRepository.findResponsibleUserAccountIds(owner.id());
        }

        // aluno maior: notifica a própria conta (pode estar nula se saiu do Customer)
        return student.getUserAccount() != null ? List.of(student.getUserAccount().getId()) : List.of();
    }

    /*
     * devolve o contato do responsável apenas quando o titular é um estudante menor de idade
     * vazio para motoristas, estudantes maiores, estudantes sem responsável ou responsável sem e-mail (anonimizado)
     * */
    public Optional<MinorResponsibleContact> resolveMinorResponsible(OwnerBuilt owner) {
        if (owner.type() != OwnerType.STUDENT) {
            return Optional.empty();
        }

        return studentRepository.findMinorResponsibleView(owner.id()).filter(view -> view.getResponsibleEmail() != null)
                .filter(view -> userProfileResolver.isMinor(view.getBirthdate()))
                .map(view -> new MinorResponsibleContact(view.getStudentName(), view.getResponsibleEmail()));
    }

}
