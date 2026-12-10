package com.vetmanager.branches;
/** Request-local operational branch; non-HTTP legacy jobs default to the original clinic. */
public final class BranchScope{
 private static final ThreadLocal<Long> CURRENT=new ThreadLocal<>();
 private BranchScope(){}
 public static long id(){Long id=CURRENT.get();return id==null?1:id;}
 public static void set(long id){CURRENT.set(id);}
 public static void clear(){CURRENT.remove();}
}
