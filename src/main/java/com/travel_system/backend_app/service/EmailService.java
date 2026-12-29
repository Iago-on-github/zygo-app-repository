package com.travel_system.backend_app.service;

import com.travel_system.backend_app.model.enums.SensitiveOperationType;
import com.travel_system.backend_app.utils.DateTimeFormats;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final DateTimeFormats dateTimeFormats;

    @Value("${platform-admin.approval-email}")
    private String approvalEmail;

    @Value("${app.base-url}")
    private String baseUrl;

    public EmailService(JavaMailSender mailSender, DateTimeFormats dateTimeFormats) {
        this.mailSender = mailSender;
        this.dateTimeFormats = dateTimeFormats;
    }

    // =========================================================
    // SENSITIVE OPERATIONS
    // =========================================================

    public void sendSensitiveOperationApprovalEmail(String pureToken, SensitiveOperationType type, Instant expiresAt) {
        String link = baseUrl + "/security/sensitive-operations/" + pureToken;

        String body = """
                <p>Uma operação que exige autorização administrativa foi solicitada na plataforma.</p>

                <div class="info-box">
                    <p><strong>Operação solicitada:</strong> %s</p>
                    <p><strong>Prazo para aprovação:</strong> %s</p>
                </div>

                <p>Para analisar e autorizar essa solicitação, utilize o botão abaixo:</p>

                %s

                <p class="notice">
                    Caso você não reconheça essa solicitação, recomendamos que não autorize a operação.
                </p>
                """.formatted(
                escapeHtml(type.toString()),
                escapeHtml(dateTimeFormats.formatInstantDate(expiresAt)),
                button(link, "Analisar solicitação")
        );

        sendHtmlEmail(
                approvalEmail,
                "Ação necessária: aprovação de operação sensível",
                "Solicitação de aprovação",
                "Uma operação sensível aguarda sua autorização.",
                body
        );
    }

    // =========================================================
    // INVITATIONS
    // =========================================================

    public void sendInvitationCreatedToUser(String userAccountEmail, String customerName, Instant expiresAt, String pureToken) {
        String link = baseUrl + "/customer/invitation/" + pureToken;

        String body = """
                <p>Olá!</p>

                <p>Você recebeu um convite para fazer parte de uma organização na <strong>Zyggo</strong>.</p>

                <div class="info-box">
                    <p><strong>Organização:</strong> %s</p>
                    <p><strong>Válido até:</strong> %s</p>
                </div>

                <p>Ao aceitar o convite, você poderá acessar os recursos disponibilizados pela organização na plataforma.</p>

                %s

                <p class="notice">
                    Esse convite possui prazo de validade. Caso não tenha solicitado ou esperado esse convite,
                    você pode simplesmente ignorar este e-mail.
                </p>
                """.formatted(
                escapeHtml(customerName),
                escapeHtml(dateTimeFormats.formatInstantDate(expiresAt)),
                button(link, "Aceitar convite")
        );

        sendHtmlEmail(
                userAccountEmail,
                "Você recebeu um novo convite!",
                "Você foi convidado!",
                "Uma organização deseja ter você na Zyggo.",
                body
        );
    }

    public void sendInvitationAcceptedToUser(String userAccountEmail, String customerName, Instant acceptedInvitationAt) {
        String body = """
                <p>Olá!</p>

                <p>Seu convite foi aceito com sucesso. Agora você faz parte da organização na Zyggo!</p>

                <div class="info-box">
                    <p><strong>Organização:</strong> %s</p>
                    <p><strong>Data de aceitação:</strong> %s</p>
                </div>

                <p>Você já pode acessar a plataforma e utilizar os recursos disponibilizados pela organização.</p>

                <p>Seja bem-vindo(a)!</p>
                """.formatted(
                escapeHtml(customerName),
                escapeHtml(dateTimeFormats.formatInstantDate(acceptedInvitationAt))
        );

        sendHtmlEmail(
                userAccountEmail,
                "Convite aceito com sucesso!",
                "Tudo certo! Convite aceito.",
                "Sua participação na organização foi confirmada.",
                body
        );
    }

    // =========================================================
    // EMAIL VERIFICATION, RECOVERY PASSWORD
    // =========================================================

    public void sendEmailVerification(String email, Instant expiresAt, String pureToken) {
        String link = baseUrl + "/verify-email/token=" + pureToken;

        String body = """
                <p>Olá!</p>

                <p>Recebemos seu cadastro na <strong>Zyggo</strong>. Para concluir essa etapa e garantir
                a segurança da sua conta, precisamos confirmar seu endereço de e-mail.</p>

                <div class="info-box">
                    <p><strong>E-mail cadastrado:</strong> %s</p>
                    <p><strong>Prazo para confirmação:</strong> %s</p>
                </div>

                <p>Clique no botão abaixo para verificar seu endereço de e-mail:</p>

                %s

                <p class="notice">
                    Se você não realizou esse cadastro, pode ignorar esta mensagem.
                    O link de verificação possui prazo de validade.
                </p>
                """.formatted(
                escapeHtml(email),
                escapeHtml(dateTimeFormats.formatInstantDate(expiresAt)),
                button(link, "Verificar meu e-mail")
        );

        sendHtmlEmail(
                email,
                "Confirme seu endereço de e-mail",
                "Vamos confirmar seu e-mail!",
                "Só falta mais uma etapa para concluir seu cadastro.",
                body
        );
    }

    public void sendRecoveryCode(String destination, String code, long validUntil) {
        String link = baseUrl + "/recovery-password/";

        String body = """
                <p>Olá!</p>

                <p>Recebemos o seu pedido para recuperação de senha da sua conta na Zyggo</p>

                <div class="info-box">
                    <p><strong>E-mail cadastrado:</strong> %s</p>
                    <p><strong>Código:</strong> %s</p>
                    <p><strong>Expira em:</strong> %s minutos</p>
                </div>

                <p>Clique no botão abaixo para voltar ao aplicativo</p>

                %s

                <p class="notice">
                    Se você não solicitou este código, ignore este e-mail. Sua senha continua a mesma, e ninguém consegue alterá-la sem este código. Nunca compartilhe o código com ninguém.
                </p>
                """.formatted(
                escapeHtml(destination),
                escapeHtml(code),
                escapeHtml(String.valueOf(validUntil)),
                button(link, "Retornar ao Zyggo")
        );

        sendHtmlEmail(
                destination,
                "Código de recuperação de senha",
                "Código de recuperação de senha",
                "Seu código para recuperação de senha chegou!",
                body
        );
    }

    public void sendPasswordChangedToUser(String email, Instant passwordChangedAt) {
        String link = baseUrl + "/login";

        String body = """
            <p>Olá!</p>

            <p>Informamos que a senha da sua conta na <strong>Zyggo</strong> foi alterada com sucesso após o processo de recuperação de senha.</p>

            <div class="info-box">
                <p><strong>E-mail da conta:</strong> %s</p>
                <p><strong>Data e horário da alteração:</strong> %s</p>
            </div>

            <p>Agora você já pode acessar sua conta utilizando a nova senha.</p>

            %s

            <p class="notice">
                Se você não reconhece essa alteração, recomendamos que entre em contato com nosso suporte imediatamente. Por segurança, nunca compartilhe sua senha com ninguém.
            </p>
            """.formatted(
                escapeHtml(email),
                escapeHtml(dateTimeFormats.formatInstantDate(passwordChangedAt)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                email,
                "Sua senha foi alterada com sucesso",
                "A senha da sua conta Zyggo foi atualizada.",
                "Confirmação de alteração de senha",
                body
        );
    }

    // =========================================================
    // CUSTOMER
    // =========================================================

    public void sendCustomerDeactivateEmailToUser(String userAccountEmail, Map<String, Object> customerInfoDetails, Instant unlinkAt) {

        String customerName = String.valueOf(customerInfoDetails.get("customerName"));
        String customerCnpj = String.valueOf(customerInfoDetails.get("customerCnpj"));
        String customerContactTelephone = String.valueOf(customerInfoDetails.get("customerContactTelephone"));
        String customerContactEmail = String.valueOf(customerInfoDetails.get("customerContactEmail"));

        String body = """
            <p>Olá!</p>

            <p>Informamos que o espaço <strong>%s</strong>, ao qual sua conta estava vinculada, foi desativado. Em decorrência disso, seu vínculo foi encerrado em <strong>%s</strong>.</p>

            <p>A partir desse momento, você não poderá mais acessar ou utilizar os serviços disponibilizados por esse espaço na plataforma Zyggo.</p>

            <p>Além disso, todos os seus dados pessoais sensíveis armazenados em decorrência desse vínculo, incluindo documentos e fotos, serão permanentemente excluídos dos nossos sistemas em 7 (sete) dias.</p>

            <p>A Zyggo, produto desenvolvido e mantido pela Mesarunner, respeita a privacidade de seus usuários e não comercializa nem disponibiliza seus dados pessoais a terceiros para fins comerciais ou próprios.</p>

            <p>Caso tenha dúvidas ou necessite de esclarecimentos sobre a desativação do espaço ou o encerramento do seu vínculo, recomendamos entrar em contato diretamente com a instituição utilizando as informações abaixo.</p>

            <div class="info-box">
                <p><strong>Instituição:</strong> %s</p>
                <p><strong>CNPJ:</strong> %s</p>
                <p><strong>Telefone para contato:</strong> %s</p>
                <p><strong>E-mail para contato:</strong> %s</p>
            </div>

            <p>Agradecemos por ter utilizado os serviços disponibilizados por essa instituição através da Zyggo. Esperamos que sua experiência tenha sido positiva!</p>

            <p>Atenciosamente,<br>
            <strong>Equipe Zyggo</strong><br>
            <span style="color: #777;">Uma solução desenvolvida e mantida pela Mesarunner.</span></p>
            """.formatted(
                escapeHtml(customerName),
                escapeHtml(dateTimeFormats.formatInstantDate(unlinkAt)),
                escapeHtml(customerName),
                escapeHtml(customerCnpj),
                escapeHtml(customerContactTelephone),
                escapeHtml(customerContactEmail)
        );

        sendHtmlEmail(
                userAccountEmail,
                "Comunicado: Encerramento do seu vínculo com " + customerName,
                "O espaço " + customerName + " foi desativado e seu vínculo foi encerrado.",
                "Informações importantes sobre o encerramento do seu vínculo",
                body
        );
    }

    public void sendCustomerReactivateEmailToCustomer(String customerContactEmail, Instant reactivateAt) {
        String link = baseUrl + "/support/implementation";

        String body = """
            <p>Olá!</p>

            <p>Informamos que o espaço da sua instituição na <strong>Zyggo</strong> foi reativado com sucesso em <strong>%s</strong>.</p>

            <p>A partir de agora, sua instituição poderá voltar a utilizar a plataforma e seus recursos para gerenciar as atividades relacionadas ao transporte universitário municipal.</p>

            <div class="info-box">
                <p><strong>Situação do espaço:</strong> ATIVO</p>
                <p><strong>Data da reativação:</strong> %s</p>
            </div>

            <p><strong>Importante sobre os dados anteriores:</strong></p>

            <p>Como o período de 7 (sete) dias após a desativação foi encerrado, a exclusão dos dados pessoais sensíveis vinculados ao espaço já foi efetivada. Portanto, a reativação não recupera documentos, fotografias ou outras informações que tenham sido permanentemente excluídas. Será necessário realizar novos cadastros e inserir novamente as informações necessárias.</p>

            <p><strong>Precisa de ajuda para configurar seu espaço?</strong></p>

            <p>A Mesarunner oferece um serviço de implantação assistida da Zyggo, pensado para instituições que desejam iniciar ou retomar suas atividades na plataforma com mais praticidade.</p>

            <p>Por meio desse serviço contratado, nossa equipe poderá auxiliar na configuração inicial do espaço, organização das informações, cadastros necessários e preparação da plataforma para utilização pela sua instituição.</p>

            <p>Se tiver interesse em conhecer as condições desse serviço e receber uma proposta, entre em contato conosco.</p>

            %s

            <p>Estamos à disposição para ajudar sua instituição a aproveitar melhor os recursos da Zyggo.</p>

            <p>Atenciosamente,<br>
            <strong>Equipe Zyggo</strong><br>
            <span style="color: #777;">Uma solução desenvolvida e mantida pela Mesarunner.</span></p>
            """.formatted(
                escapeHtml(dateTimeFormats.formatInstantDate(reactivateAt)),
                escapeHtml(dateTimeFormats.formatInstantDate(reactivateAt)),
                button(link, "Conhecer o serviço de implantação")
        );

        sendHtmlEmail(
                customerContactEmail,
                "Seu espaço na Zyggo foi reativado!",
                "A plataforma está novamente disponível para sua instituição. Confira também nosso serviço de implantação assistida.",
                "Reativação concluída com sucesso!",
                body
        );
    }

    public void sendCustomerReactivateEmailToUsers(String userAccountEmail, String customerContactEmail, Instant reactivateAt) {
        String link = baseUrl + "/login";

        String body = """
            <p>Olá!</p>

            <p>Informamos que o espaço da instituição ao qual sua conta estava vinculada na <strong>Zyggo</strong> foi reativado com sucesso em <strong>%s</strong>.</p>

            <div class="info-box">
                <p><strong>Situação do espaço:</strong> ATIVO</p>
                <p><strong>Data da reativação:</strong> %s</p>
            </div>

            <p>Com a reativação, você já pode acessar novamente sua conta e utilizar os serviços disponibilizados pela instituição na plataforma.</p>

            %s

            <p>Caso tenha dúvidas ou precise de esclarecimentos, entre em contato diretamente com a instituição pelo e-mail <strong>%s</strong>.</p>

            <p>Atenciosamente,<br>
            <strong>Equipe Zyggo</strong><br>
            <span style="color: #777;">Uma solução desenvolvida e mantida pela Mesarunner.</span></p>
            """.formatted(
                escapeHtml(dateTimeFormats.formatInstantDate(reactivateAt)),
                escapeHtml(dateTimeFormats.formatInstantDate(reactivateAt)),
                button(link, "Acessar a Zyggo"),
                escapeHtml(customerContactEmail)
        );

        sendHtmlEmail(
                userAccountEmail,
                "Seu acesso à Zyggo foi restabelecido!",
                "O espaço da sua instituição foi reativado. Você já pode acessar sua conta novamente.",
                "Seu acesso está disponível novamente!",
                body
        );
    }

    public void sendCustomerReactivateEmailToCustomerWithoutDeactivateBefore(String customerContactEmail, Instant reactivateAt) {
        String link = baseUrl + "/login";

        String body = """
            <p>Olá!</p>

            <p>Informamos que o espaço da sua instituição na <strong>Zyggo</strong> foi reativado com sucesso em <strong>%s</strong>.</p>

            <div class="info-box">
                <p><strong>Situação do espaço:</strong> ATIVO</p>
                <p><strong>Data da reativação:</strong> %s</p>
                <p><strong>Dados e configurações:</strong> PRESERVADOS</p>
            </div>

            <p>Como a reativação ocorreu dentro do período de tolerância, todas as informações, configurações e registros do seu espaço foram preservados. Você já pode voltar a utilizar normalmente os recursos da plataforma.</p>

            %s

            <p>Agradecemos por continuar utilizando a Zyggo. Estamos à disposição para ajudar sua instituição sempre que necessário.</p>

            <p>Atenciosamente,<br>
            <strong>Equipe Zyggo</strong><br>
            <span style="color: #777;">Uma solução desenvolvida e mantida pela Mesarunner.</span></p>
            """.formatted(
                escapeHtml(dateTimeFormats.formatInstantDate(reactivateAt)),
                escapeHtml(dateTimeFormats.formatInstantDate(reactivateAt)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                customerContactEmail,
                "Seu espaço na Zyggo foi reativado com sucesso!",
                "Tudo foi restaurado e as informações do seu espaço foram preservadas.",
                "Seu espaço está ativo novamente!",
                body
        );
    }


    // =========================================================
    // INACTIVATION, ANONYMIZATION AND REMOVAL
    // =========================================================

    public void sendAccountInactivationWarningToUser(String email, Instant inactivationDate) {
        String link = baseUrl + "/inactivation/warning";

        String body = """
                <p>Olá!</p>

                <p>Identificamos que sua conta está há algum tempo sem atividade.
                Por esse motivo, ela está programada para ser inativada.</p>

                <div class="info-box warning-box">
                    <p><strong>Data prevista para inativação:</strong> %s</p>
                </div>

                <p>Para evitar a inativação, basta acessar sua conta na Zyggo antes da data informada.</p>

                %s

                <p class="notice">
                    A inativação poderá limitar temporariamente seu acesso à plataforma.
                </p>
                """.formatted(
                escapeHtml(dateTimeFormats.formatInstantDate(inactivationDate)),
                button(link, "Acessar minha conta")
        );

        sendHtmlEmail(
                email,
                "Aviso: sua conta poderá ser inativada",
                "Sua conta está prestes a ser inativada",
                "Precisamos da sua atenção para manter sua conta ativa.",
                body
        );
    }

    public void sendAccountInactivationBySystemAlert(String email, Instant anonymizationDate) {
        String link = baseUrl + "/inactivation/";

        String body = """
                <p>Olá!</p>

                <p>Sua conta foi inativada automaticamente devido à ausência prolongada de acessos.</p>

                <div class="info-box warning-box">
                    <p><strong>Status:</strong> Conta inativada</p>
                    <p><strong>Prazo para reativação:</strong> %s</p>
                </div>

                <p>Você ainda pode reativar sua conta acessando novamente a plataforma dentro do prazo informado.</p>

                <p><strong>Importante:</strong> caso a conta não seja reativada até a data indicada,
                seus dados pessoais serão anonimizados pelo sistema. Essa etapa é definitiva.</p>

                %s
                """.formatted(
                escapeHtml(dateTimeFormats.formatInstantDate(anonymizationDate)),
                button(link, "Acessar minha conta")
        );

        sendHtmlEmail(
                email,
                "Sua conta foi inativada: ação necessária",
                "Sua conta foi inativada",
                "Você ainda pode reativá-la antes da anonimização dos seus dados.",
                body
        );
    }

    public void sendAccountAnonymizationWarningToUser(String email, Instant anonymizedDate) {
        String link = baseUrl + "/anonymization/";

        String body = """
                <p>Olá!</p>

                <p>Este é um aviso importante sobre sua conta na Zyggo.</p>

                <p>Como sua conta permanece inativa, seus dados pessoais estão programados para anonimização.</p>

                <div class="info-box warning-box">
                    <p><strong>Data prevista para anonimização:</strong> %s</p>
                </div>

                <p><strong>Atenção:</strong> essa ação é definitiva. Após a anonimização,
                os dados pessoais serão removidos e não poderão ser recuperados.</p>

                <p>Se deseja manter sua conta, acesse a plataforma antes da data informada.</p>

                %s
                """.formatted(
                escapeHtml(dateTimeFormats.formatInstantDate(anonymizedDate)),
                button(link, "Verificar minha conta")
        );

        sendHtmlEmail(
                email,
                "Último aviso: seus dados serão anonimizados",
                "Último aviso antes da anonimização",
                "Sua conta está próxima de passar por uma alteração definitiva.",
                body
        );
    }

    public void sendAccountRemovalWarningToUser(String email, Instant removalDate) {
        String link = baseUrl + "/remotion/";

        String body = """
                <p>Olá!</p>

                <p>Estamos entrando em contato para informar que sua conta está programada para remoção
                devido à ausência prolongada de atividade.</p>

                <div class="info-box warning-box">
                    <p><strong>Data prevista para remoção:</strong> %s</p>
                </div>

                <p>Essa ação é definitiva e não poderá ser desfeita.</p>

                <p>Caso deseje manter sua conta, acesse a plataforma antes da data informada.</p>

                %s
                """.formatted(
                escapeHtml(dateTimeFormats.formatInstantDate(removalDate)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                email,
                "Aviso importante: sua conta será removida",
                "Sua conta está programada para remoção",
                "Esta é uma última comunicação sobre a situação da sua conta.",
                body
        );
    }

    // =========================================================
    // TRANSPORT REGISTRATION
    // =========================================================

    public void sendRegistrationRenewalWindowOpened(String ownerEmail, LocalDate termEnd) {
        String link = baseUrl + "/renewal/opened";

        String body = """
                <p>Olá!</p>

                <p>Estamos entrando em contato para informar que o período para renovação de matrícula está aberta. Atualmente a sua matrícula está INATIVA.</p>

                <div class="info-box warning-box">
                    <p><strong>O período vale até:</strong> %s</p>
                </div>

                <p>Renove a sua matrícula antes da data informada para manter a sua conta funcional.</p>

                %s
                """.formatted(
                escapeHtml(dateTimeFormats.localDateFormat(termEnd)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                ownerEmail,
                "Aviso importante: Período de renovação de matrícula aberto",
                "Você está com a matrícula inativa, e pode renova-la já.",
                "",
                body
        );
    }

    public void sendRegistrationRenewalWindowOpenedToResponsible(String responsibleEmail, String studentName, LocalDate termEnd) {
        String link = baseUrl + "/renewal/opened";

        String body = """
            <p>Olá!</p>

            <p>Informamos que o período de renovação de matrícula já está aberto. Identificamos que a matrícula do estudante <strong>%s</strong> encontra-se <strong>INATIVA</strong>.</p>

            <p>É importante regularizar a situação dentro do prazo para garantir a continuidade do acesso aos serviços de transporte.</p>

            <div class="info-box warning-box">
                <p><strong>Estudante:</strong> %s</p>
                <p><strong>Prazo para renovação:</strong> %s</p>
            </div>

            <p>Realize a renovação antes da data informada para manter o funcionamento normal do serviço.</p>

            %s
            """.formatted(
                escapeHtml(studentName),
                escapeHtml(studentName),
                escapeHtml(dateTimeFormats.localDateFormat(termEnd)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                responsibleEmail,
                "Aviso importante: Período de renovação de matrícula aberto",
                "A matrícula de " + studentName + " está inativa e já pode ser renovada.",
                "",
                body
        );
    }

    public void sendRegistrationExpiring(String ownerEmail, LocalDate termEnd, long daysLeft) {
        String link = baseUrl + "/renewal/expiring";

        String body = """
                <p>Olá!</p>

                <p>Estamos entrando em contato para informar que o período para renovação da matrícula está acabando. Você tem %s dias restantes para renovação.
                Atualmente a sua matrícula está INATIVA.</p>

                <div class="info-box warning-box">
                    <p><strong>O período vale até:</strong> %s</p>
                </div>

                <p>Renove a sua matrícula antes da data informada para manter a sua conta funcional.</p>

                %s
                """.formatted(
                escapeHtml(String.valueOf(daysLeft)),
                escapeHtml(dateTimeFormats.localDateFormat(termEnd)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                ownerEmail,
                "Aviso importante: Período para renovação da matrícula expirando",
                "Você está com a matrícula inativa, e pode renova-la já antes de acabar o prazo",
                "",
                body
        );
    }

    public void sendRegistrationExpiringToResponsible(String responsibleEmail, String studentName, LocalDate termEnd, long daysLeft) {
        String link = baseUrl + "/renewal/expiring";

        String body = """
            <p>Olá!</p>

            <p>Estamos entrando em contato para lembrar que o prazo para renovação da matrícula do estudante <strong>%s</strong> está chegando ao fim.</p>

            <p>Atualmente, a matrícula do estudante encontra-se <strong>INATIVA</strong>. Você tem <strong>%s dias restantes</strong> para realizar a renovação e regularizar a situação.</p>

            <div class="info-box warning-box">
                <p><strong>Estudante:</strong> %s</p>
                <p><strong>Prazo final para renovação:</strong> %s</p>
            </div>

            <p>Recomendamos que a renovação seja realizada o quanto antes, evitando que o prazo expire e garantindo a continuidade do acesso aos serviços de transporte.</p>

            %s
            """.formatted(
                escapeHtml(studentName),
                escapeHtml(String.valueOf(daysLeft)),
                escapeHtml(studentName),
                escapeHtml(dateTimeFormats.localDateFormat(termEnd)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                responsibleEmail,
                "Atenção: Prazo para renovação de matrícula próximo do fim",
                "A matrícula de " + studentName + " precisa ser renovada. Restam " + daysLeft + " dias.",
                "",
                body
        );
    }

    public void sendRegistrationGracePeriodStarted(String ownerEmail, LocalDate termEnd, LocalDate graceEnd) {
        String link = baseUrl + "/renewal/grace-started";

        String body = """
            <p>Olá!</p>

            <p>Informamos que o prazo regular para renovação da sua matrícula já expirou. Entretanto, você ainda está dentro do período de tolerância e poderá regularizar sua matrícula até a data indicada abaixo.</p>

            <div class="info-box warning-box">
                <p><strong>Situação da matrícula:</strong> INATIVA</p>
                <p><strong>Prazo regular encerrado em:</strong> %s</p>
                <p><strong>Prazo final para renovação:</strong> %s</p>
            </div>

            <p>É importante realizar a renovação dentro do período de tolerância para evitar o bloqueio do acesso aos serviços de transporte.</p>

            %s
            """.formatted(
                escapeHtml(dateTimeFormats.localDateFormat(termEnd)),
                escapeHtml(dateTimeFormats.localDateFormat(graceEnd)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                ownerEmail,
                "Atenção: Período de tolerância para renovação iniciado",
                "O prazo regular da sua matrícula expirou. Você ainda pode renová-la até " +
                        dateTimeFormats.localDateFormat(graceEnd) + ".",
                "",
                body
        );
    }

    public void sendRegistrationGracePeriodStartedToResponsible(String responsibleEmail, String studentName, LocalDate termEnd, LocalDate graceEnd) {
        String link = baseUrl + "/renewal/grace-started";

        String body = """
            <p>Olá!</p>
            
            <p>Informamos que o prazo regular para renovação da matrícula do estudante <strong>%s</strong> já expirou. Entretanto, ainda está dentro do período de tolerância, sendo possível regularizar a matrícula até a data indicada abaixo.</p>
            
            <div class="info-box warning-box">
                <p><strong>Estudante:</strong> %s</p>
                <p><strong>Situação da matrícula:</strong> INATIVA</p>
                <p><strong>Prazo regular encerrado em:</strong> %s</p>
                <p><strong>Prazo final para renovação:</strong> %s</p>
            </div>
            
            <p>Recomendamos que a renovação seja realizada dentro do período de tolerância, evitando o bloqueio do acesso do estudante aos serviços de transporte.</p>
            %s
            """.formatted(
                escapeHtml(studentName),
                escapeHtml(studentName),
                escapeHtml(dateTimeFormats.localDateFormat(termEnd)),
                escapeHtml(dateTimeFormats.localDateFormat(graceEnd)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                responsibleEmail,
                "Atenção: Período de tolerância para renovação iniciado",
                "A matrícula de " + studentName + " está inativa e pode ser renovada até " +
                        dateTimeFormats.localDateFormat(graceEnd) + ".",
                "",
                body
        );
    }

    public void sendRegistrationBlockWarning(String ownerEmail, String registrationNumber, LocalDate graceEnd) {
        String link = baseUrl + "/renewal/block-approaching";

        String body = """
            <p>Olá!</p>

            <p>Informamos que o prazo regular para renovação da sua matrícula já expirou e que ela está próxima de ser bloqueada. Entretanto, você ainda poderá regularizar sua situação até a data indicada abaixo.</p>

            <div class="info-box warning-box">
                <p><strong>Situação da matrícula:</strong> INATIVA</p>
                <p><strong>Número da matrícula:</strong> %s</p>
                <p><strong>Prazo final para renovação:</strong> %s</p>
            </div>

            <p>Realize a renovação dentro do período de tolerância para evitar o bloqueio do acesso aos serviços de transporte.</p>

            %s
            """.formatted(
                escapeHtml(registrationNumber),
                escapeHtml(dateTimeFormats.localDateFormat(graceEnd)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                ownerEmail,
                "Atenção: Sua matrícula está próxima de ser bloqueada",
                "O prazo regular para renovação expirou. Regularize sua matrícula até " +
                        dateTimeFormats.localDateFormat(graceEnd) + " para evitar o bloqueio.",
                "",
                body
        );
    }

    public void sendRegistrationBlockWarningToResponsible(String responsibleEmail, String studentName, String registrationNumber, LocalDate graceEnd) {
        String link = baseUrl + "/renewal/block-approaching";

        String body = """
            <p>Olá!</p>

            <p>Estamos entrando em contato para informar que a matrícula do estudante <strong>%s</strong> está próxima de ser bloqueada, pois o prazo regular para renovação já expirou.</p>

            <p>Entretanto, ainda é possível regularizar a situação dentro do período de tolerância, até a data indicada abaixo.</p>

            <div class="info-box warning-box">
                <p><strong>Estudante:</strong> %s</p>
                <p><strong>Situação da matrícula:</strong> INATIVA</p>
                <p><strong>Número da matrícula:</strong> %s</p>
                <p><strong>Prazo final para renovação:</strong> %s</p>
            </div>

            <p>Recomendamos que a renovação seja realizada o quanto antes. Caso o prazo expire sem a regularização, o acesso do estudante aos serviços de transporte será bloqueado.</p>

            %s
            """.formatted(
                escapeHtml(studentName),
                escapeHtml(studentName),
                escapeHtml(registrationNumber),
                escapeHtml(dateTimeFormats.localDateFormat(graceEnd)),
                button(link, "Acessar a Zyggo")
        );

        sendHtmlEmail(
                responsibleEmail,
                "Atenção: Matrícula de " + studentName + " próxima de ser bloqueada",
                "A matrícula de " + studentName + " precisa ser renovada até " +
                        dateTimeFormats.localDateFormat(graceEnd) + " para evitar o bloqueio.",
                "",
                body
        );
    }

    // =========================================================
    // EMAIL STRUCTURE
    // =========================================================

    private void sendHtmlEmail(String to, String subject, String title, String subtitle, String body) {
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();

            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage,
                    true,
                    StandardCharsets.UTF_8.name()
            );

            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(buildEmailLayout(title, subtitle, body), true);

            mailSender.send(mimeMessage);

        } catch (MessagingException e) {
            throw new IllegalStateException("Não foi possível montar o e-mail.", e);
        }
    }

    private String buildEmailLayout(String title, String subtitle, String body) {
        return """
                <!DOCTYPE html>
                <html lang="pt-BR">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>%s</title>
                </head>

                <body style="margin:0; padding:0; background-color:#f4f4f4;
                             font-family:Arial, Helvetica, sans-serif; color:#292929;">

                    <table role="presentation" width="100%%" cellspacing="0" cellpadding="0"
                           style="background-color:#f4f4f4; padding:32px 12px;">
                        <tr>
                            <td align="center">

                                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0"
                                       style="max-width:600px; background-color:#ffffff;
                                              border-radius:10px; overflow:hidden;">

                                    <span style="font-size:25px; font-weight:bold; color:#ffffff;">
                                        Zyggo
                                    </span>
                                    <span style="font-size:11px; color:#ffffff; opacity:0.85;">
                                        | by Mesarunner
                                    </span>
                                    <tr>
                                        <td style="padding:35px 32px 20px;">
                                            <h1 style="margin:0 0 10px; font-size:23px;
                                                       line-height:1.3; color:#202020;">
                                                %s
                                            </h1>

                                            <p style="margin:0; color:#777777;
                                                      font-size:14px; line-height:1.5;">
                                                %s
                                            </p>
                                        </td>
                                    </tr>

                                    <tr>
                                        <td style="padding:10px 32px 35px;
                                                   font-size:15px; line-height:1.7;">
                                            %s
                                        </td>
                                    </tr>

                                    %s

                                </table>

                            </td>
                        </tr>
                    </table>

                </body>
                </html>
                """.formatted(escapeHtml(title), escapeHtml(title), escapeHtml(subtitle), body, footer());
    }

    // =========================================================
    // FOOTER
    // =========================================================


    private String footer() {
        return """
            <tr>
                <td style="background-color:#fafafa; border-top:1px solid #eeeeee;
                           padding:25px 32px;">

                    <p style="margin:0 0 4px; font-size:15px;
                              font-weight:bold; color:#292929;">
                        Zyggo
                        <span style="font-size:11px; font-weight:normal; color:#999999;">
                            | by Mesarunner
                        </span>
                    </p>

                    <p style="margin:0 0 12px; font-size:12px;
                              line-height:1.6; color:#777777;">
                        Plataforma de gestão e acompanhamento do transporte universitário.
                    </p>

                    <p style="margin:0 0 12px; font-size:12px;
                              line-height:1.6; color:#777777;">
                        Este é um e-mail automático. Por favor, não responda diretamente a esta mensagem.
                    </p>

                    <p style="margin:0 0 12px; font-size:12px; color:#777777;">
                        Precisa de ajuda?
                        <a href="mailto:support@Zyggo.com"
                           style="color:#e67e22; text-decoration:none;">
                            support@Zyggo.com
                        </a>
                    </p>

                    <p style="margin:0 0 8px; font-size:11px; color:#aaaaaa;">
                        Zyggo é um produto desenvolvido e mantido pela Mesarunner.
                    </p>

                    <p style="margin:0; font-size:11px; color:#aaaaaa;">
                        © 2026 Mesarunner. Todos os direitos reservados.
                    </p>

                </td>
            </tr>
            """;
    }


    // =========================================================
    // REUSABLE COMPONENTS
    // =========================================================

    private String button(String link, String label) {
        return """
                <table role="presentation" cellspacing="0" cellpadding="0"
                       style="margin:25px 0;">
                    <tr>
                        <td align="center" bgcolor="#f28c28"
                            style="border-radius:6px;">
                            <a href="%s"
                               style="display:inline-block; padding:13px 25px;
                                      color:#ffffff; font-size:14px;
                                      font-weight:bold; text-decoration:none;">
                                %s
                            </a>
                        </td>
                    </tr>
                </table>
                """.formatted(escapeHtml(link), escapeHtml(label));
    }

    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }

        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}

