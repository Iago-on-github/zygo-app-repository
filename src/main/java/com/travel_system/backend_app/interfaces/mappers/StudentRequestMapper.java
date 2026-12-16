package com.travel_system.backend_app.interfaces.mappers;

import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.Institution;
import com.travel_system.backend_app.model.Student;
import com.travel_system.backend_app.model.dtos.invitation.student.StudentProfileDTO;
import com.travel_system.backend_app.model.dtos.request.*;
import org.mapstruct.*;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface StudentRequestMapper {

    @Mapping(target = "address", source = "addressUpdate")
    @Mapping(target = "telephone", ignore = true)
    @Mapping(target = "name", source = "name")
    @Mapping(target = "lastName", source = "lastName")
    @Mapping(target = "birthdate", source = "birthdate")
    @Mapping(target = "cpf", ignore = true)
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE, ignoreByDefault = true)
    void studentUpdateFromDTO(StudentUpdateDTO dto, @MappingTarget Student student);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "name", source = "studentAccept.name")
    @Mapping(target = "cpf", ignore = true)
    @Mapping(target = "address", source = "studentAccept.addressRequest")
    @Mapping(target = "lastName", source = "studentAccept.lastName")
    @Mapping(target = "telephone", ignore = true)
    @Mapping(target = "birthdate", source = "studentAccept.birthdate")
    Student toEntity(StudentProfileDTO studentProfileDTO);

    // mapeamentos auxiliares
    // atualiza o endereço existente: campos nulos no dto não sobrescrevem os valores atuais
    @Mapping(target = "id", ignore = true)
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateAddressFromDTO(AddressUpdateDTO dto, @MappingTarget Address address);

    @Mapping(target = "id", ignore = true)
    Address toAddress(AddressRequestDTO dto);

/*    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "courses", ignore = true)
    Institution toInstitutionUpdate(InstitutionUpdateDTO dto);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "status", ignore = true)
    Institution toInstitution(InstitutionRequestDTO dto);*/
}
