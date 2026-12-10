package com.vetmanager.inventory;

public final class InventoryException extends RuntimeException{
    public final int status;
    public InventoryException(int status,String message){super(message);this.status=status;}
}
