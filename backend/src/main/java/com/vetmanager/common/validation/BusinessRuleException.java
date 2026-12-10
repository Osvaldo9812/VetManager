package com.vetmanager.common.validation;
public final class BusinessRuleException extends RuntimeException {
 private final String code;private final int status;
 public BusinessRuleException(int status,String code,String message){super(message);this.status=status;this.code=code;}
 public String code(){return code;}public int status(){return status;}
}
