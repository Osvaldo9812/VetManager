package com.vetmanager.surgery;

import java.time.Instant;
record SurgicalTeamMember(String id,String userId,String name,String role,String assignedBy,Instant assignedAt,
                          String revokedBy,Instant revokedAt) {}
