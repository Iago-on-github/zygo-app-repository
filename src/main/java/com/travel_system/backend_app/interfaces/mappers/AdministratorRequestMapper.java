package com.travel_system.backend_app.interfaces.mappers;

import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.Administrator;
import com.travel_system.backend_app.model.dtos.invitation.admin.AdministratorProfileDTO;
import com.travel_system.backend_app.model.dtos.request.AddressRequestDTO;
import com.travel_system.backend_app.model.dtos.request.AddressUpdateDTO;
import com.travel_system.backend_app.model.dtos.request.AdministratorUpdateDTO;
import org.mapstruct.*;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface AdministratorRequestMapper {

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "jobTitle", source = "administratorInvitation.jobTitle")
    @Mapping(target = "name", source = "administratorAccept.name")
    @Mapping(target = "lastName", source = "administratorAccept.lastName")
    @Mapping(target = "cpf", source = "administratorAccept.cpf")
    @Mapping(target = "address", source = "administratorAccept.addressRequest")
    @Mapping(target = "birthdate", source = "administratorAccept.birthdate")
    @Mapping(target = "telephone", ignore = true)
    Administrator toEntity(AdministratorProfileDTO profileDTO);

    @Mapping(target = "address", source = "addressUpdate")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "lastName", source = "lastName")
    @Mapping(target = "birthdate", source = "birthdate")
    @Mapping(target = "jobTitle", source = "jobTitle")
    @Mapping(target = "telephone", ignore = true)
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE, ignoreByDefault = true)
    void administratorUpdateFromDTO(AdministratorUpdateDTO admUpdateDTO, @MappingTarget Administrator admEntity);

    @Mapping(target = "id", ignore = true)
    Address toAddress(AddressRequestDTO dto);

    // atualiza o endereço existente: campos nulos no dto não sobrescrevem os valores atuais
    @Mapping(target = "id", ignore = true)
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateAddressFromDTO(AddressUpdateDTO dto, @MappingTarget Address address);
}
