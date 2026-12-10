package com.vetmanager.surgery;

import java.time.Instant;
record ConsentDocument(String id,String name,int size,String signedBy,Instant signedAt,String actor,Instant recordedAt) {}
