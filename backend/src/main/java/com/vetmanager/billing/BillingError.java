package com.vetmanager.billing;
public final class BillingError extends RuntimeException{
 public final int status;public final String code;
 public BillingError(int status,String code,String message){super(message);this.status=status;this.code=code;}
}
