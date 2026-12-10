package com.vetmanager.hospitalization;

import java.util.List;
record Hospitalization(HospitalizationDtos.Summary patient,boolean canManage,boolean canCare,
                       List<HospitalizationStay> stays,List<HospitalizationMonitoring> monitoring,
                       List<FeedingRecord> feeding,List<MedicationAdministration> medication,
                       List<HospitalizationDtos.Order> orders,DischargeRecord discharge) {}
