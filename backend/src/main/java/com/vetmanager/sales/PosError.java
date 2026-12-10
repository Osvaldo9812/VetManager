package com.vetmanager.sales;
public final class PosError extends RuntimeException{
 public final int status;public PosError(int status,String message){super(message);this.status=status;}
}
