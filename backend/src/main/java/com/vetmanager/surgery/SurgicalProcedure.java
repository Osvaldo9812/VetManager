package com.vetmanager.surgery;

import java.util.List;
record SurgicalProcedure(SurgeryDtos.Summary surgery,boolean canManage,boolean canDocument,boolean canCare,boolean canAttach,
                         List<SurgicalTeamMember> team,List<SurgeryDtos.Event> events,
                         List<SurgeryDtos.Document> attachments,List<ConsentDocument> consents) {}
