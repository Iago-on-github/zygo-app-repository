package com.travel_system.backend_app.config.constants;

/*
* responsável por armazenar o tipo de rota para o front-end para aquele tipo de envio específico (notficação, email, etc)
*
* o link precisa ser formado por uma rota do front-end, por enquanto que ele nao existe aqui é apenas definido o que faz e alterado em um so lugar
*
* tambem será preciso adicionar os dados complementares, como, por exemplo, o id.
* */

public enum FrontRoutesConstants {

    LOGIN, // rota para o login
    ADMIN_DRIVERS, // rota para o gerenciamento de motoristas
    CONFIGURATIONS // rota para as configurações da conta do usuário

}
