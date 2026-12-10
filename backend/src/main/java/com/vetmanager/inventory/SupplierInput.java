package com.vetmanager.inventory;
import jakarta.validation.constraints.*;
public record SupplierInput(@NotBlank @Size(max=160)String name,
 @Pattern(regexp="^$|^\\+?[0-9]{7,15}$")String phone,@Email @Size(max=254)String email,
 @Size(max=500)String address,boolean active,@Min(0)long version,@NotBlank @Size(max=255)String reason){}
