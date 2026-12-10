package com.vetmanager.billing.pac;
/** The code is safe to persist; never include raw provider bodies or credentials in it. */
public final class PacFailure extends RuntimeException{
 public final String code;public final boolean uncertain;
 public PacFailure(String code,boolean uncertain){super(code);this.code=code;this.uncertain=uncertain;}
}
