package com.vetmanager.branches;
public final class BranchError extends RuntimeException{public final int status;public BranchError(int status,String message){super(message);this.status=status;}}
