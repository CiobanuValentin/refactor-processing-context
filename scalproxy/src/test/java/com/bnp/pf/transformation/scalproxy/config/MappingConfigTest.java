package com.bnp.pf.transformation.scalproxy.config;

import com.bnp.pf.scalproxy.client.model.EntityDto;
import com.bnp.pf.scalproxy.client.model.PersonDto;
import com.bnp.pf.scalproxy.client.model.PersonInitialDto;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.modelmapper.ModelMapper;

import java.time.LocalDateTime;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// Neschimbat (transcris din poze, 04.12). MappingConfig insasi nu era in poze.
class MappingConfigTest {
    private ModelMapper modelMapper;

    @BeforeEach
    void setUp() {
        MappingConfig mappingConfig = new MappingConfig();
        modelMapper = mappingConfig.modelMapper();
    }

    @Test
    void modelMapper_shouldPassValidation() {
        assertNotNull(modelMapper);
    }

    @Test
    void replaceEmptyOrNull_whenSourceEmpty_shouldReturnEmptyString() {
        Organisation organisation = new Organisation();
        organisation.setStatutoryName(null);

        EntityDto entity = modelMapper.map(organisation, EntityDto.class);
        assertEquals("", entity.getName());
    }

    @Test
    void replaceEmptyOrNull_whenSourceHasValue_shouldReturnValue() {
        Organisation organisation = new Organisation();
        organisation.setStatutoryName("Test Organisation");

        EntityDto entity = modelMapper.map(organisation, EntityDto.class);
        assertEquals("Test Organisation", entity.getName());
    }

    @Test
    void localDateToCalendar_whenSouceNull_shouldReturnNull() {
        Organisation organisation = new Organisation();
        organisation.setEstablishmentDate(null);

        EntityDto entity = modelMapper.map(organisation, EntityDto.class);
        assertNull(entity.getDate());
    }

    @ParameterizedTest
    @MethodSource("removeSpaceAndDotsCases")
    void removeSpaceAndDots_whenSourceNull_shouldReturnEmptyString() {
        Customer customer = new Customer();
        customer.setInitialsName(null);
        customer.setBusinessKey("BK-001");
        customer.setLastName("Doe");

        PersonInitialDto personInitial = modelMapper.map(customer, PersonInitialDto.class);
        assertEquals("", personInitial.getInitial());
    }

    private static Stream<Arguments> removeSpaceAndDotsCases() {
        return Stream.of(
                Arguments.of(null, ""),
                Arguments.of("J. K.", "JK"),
                Arguments.of("JK", "JK")
        );
    }

    @Test
    void lastNameWithPrefix_whenSourceNull_shouldReturnEmptyString() {
        Customer customer = new Customer();
        customer.setLastName(null);
        customer.setBusinessKey("BK-004");

        PersonDto person = modelMapper.map(customer, PersonDto.class);
        assertNull(person.getName());
    }

    @Test
    void lastNameWithPrefix_whenPrefixLastNameIsNull_shouldReturnLastName() {
        Customer customer = new Customer();
        customer.setLastName("Smith");
        customer.setPrefixLastName(null);
        customer.setBusinessKey("BK-005");
        customer.setFirstName("John");

        PersonDto person = modelMapper.map(customer, PersonDto.class);
        assertEquals("Smith", person.getName());
    }

    @Test
    void lastNameWithPrefix_whenPrefixLastNamePresent_shouldConcatenate() {
        Customer customer = new Customer();
        customer.setLastName("Berg");
        customer.setPrefixLastName("van den");
        customer.setBusinessKey("BK-006");
        customer.setFirstName("John");

        PersonDto person = modelMapper.map(customer, PersonDto.class);

        assertTrue(person.getName().contains("van den"));
        assertTrue(person.getName().contains("Berg"));
    }

    @Test
    void organisationToEntity_shouldMapAllFields() {
        Organisation organisation = new Organisation();
        organisation.setStatutoryName("Test Organisation");
        organisation.setBusinessKey("BK-001");
        organisation.setEstablishmentDate(LocalDateTime.of(2026, 3, 17, 15, 52, 0));

        EntityDto entity = modelMapper.map(organisation, EntityDto.class);

        assertNotNull(entity);
    }

    @Test
    void customerToPerson_shouldMapAllFields() {
        Customer customer = new Customer();
        customer.setBusinessKey("BK-CUST-001");
        customer.setFirstName("John");
        customer.setLastName("Doe");
        customer.setPrefixLastName(null);
        customer.setBirthDate(LocalDateTime.of(1990, 3, 17, 15, 52, 0));

        PersonDto person = modelMapper.map(customer, PersonDto.class);

        assertNotNull(person);
        assertEquals("John", person.getFirstName());
    }

    @Test
    void customerToPersonInitial_shouldMapAllFields() {
        Customer customer = new Customer();
        customer.setBusinessKey("BK-CUST-002");
        customer.setInitialsName("J.K.");
        customer.setLastName("Rowling");
        customer.setPrefixLastName(null);
        customer.setBirthDate(LocalDateTime.of(1990, 3, 17, 15, 52, 0));

        PersonInitialDto personInitial = modelMapper.map(customer, PersonInitialDto.class);

        assertNotNull(personInitial);
    }

    @Test
    void customerToPerson_maidenName_shouldBeEmpty() {
        Customer customer = new Customer();
        customer.setBusinessKey("BK-CUST-003");
        customer.setFirstName("John");
        customer.setLastName("Doe");

        PersonDto person = modelMapper.map(customer, PersonDto.class);
        assertEquals("", person.getMaidenName());
    }

    @Test
    void customerToPersonInitial_maidenName_shouldBeEmpty() {
        Customer customer = new Customer();
        customer.setBusinessKey("BK-CUST-004");
        customer.setInitialsName("J.K.");
        customer.setLastName("Rowling");

        PersonInitialDto personInitial = modelMapper.map(customer, PersonInitialDto.class);

        assertEquals("", personInitial.getMaidenName());
    }
}
