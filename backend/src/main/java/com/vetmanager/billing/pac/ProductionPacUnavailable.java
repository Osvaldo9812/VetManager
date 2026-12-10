package com.vetmanager.billing.pac;
public final class ProductionPacUnavailable implements PacAdapter{
 public Capabilities capabilities(){return new Capabilities("PRODUCTION_NOT_CONFIGURED","LIVE",false,false);}
 public Result execute(Request request){throw new PacFailure("PAC_PRODUCTION_NOT_CONFIGURED",false);}
}
