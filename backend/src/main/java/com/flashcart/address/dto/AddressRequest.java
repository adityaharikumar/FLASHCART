package com.flashcart.address.dto;

import jakarta.validation.constraints.*;

public record AddressRequest(
    @NotBlank @Size(max=100) String fullName,
    @NotBlank @Pattern(regexp="[0-9]{10}") String phone,
    @NotBlank @Size(max=250) @com.fasterxml.jackson.annotation.JsonAlias("addressLine1") String addressLine,
    @NotBlank @Size(max=80) String city,
    @NotBlank @Size(max=80) String state,
    @NotBlank @Pattern(regexp="[0-9]{6}") String pincode
) {}
