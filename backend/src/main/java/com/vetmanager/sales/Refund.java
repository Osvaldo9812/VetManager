package com.vetmanager.sales;
import java.time.Instant;
public record Refund(String id,String sessionId,String reason,String actor,Instant recordedAt){}
