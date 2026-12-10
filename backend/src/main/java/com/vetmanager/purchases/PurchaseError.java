package com.vetmanager.purchases;
final class PurchaseError extends RuntimeException{
 final int status;PurchaseError(int status,String message){super(message);this.status=status;}
}
