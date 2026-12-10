package com.vetmanager.cash;
public record PaymentMethod(String id,String code,String name,boolean cash,boolean active,long version){}
