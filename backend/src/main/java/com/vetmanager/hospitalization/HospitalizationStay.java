package com.vetmanager.hospitalization;

import java.time.Instant;
record HospitalizationStay(String id,String kennelId,String kennel,Instant startedAt,Instant endedAt,String actor) {}
