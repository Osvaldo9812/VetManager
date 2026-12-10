package com.vetmanager.common.validation;
import java.util.function.Supplier;
public final class BusinessRules {
 private BusinessRules() {}
 /** Keep module-specific errors while sharing stale-version and duplicate-row predicates. */
 public static void version(long actual,long expected,Supplier<? extends RuntimeException> error){if(expected<0||actual!=expected)throw error.get();}
 public static <T> boolean distinct(java.util.Collection<T> values){return values.stream().distinct().count()==values.size();}
}
