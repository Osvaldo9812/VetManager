package com.vetmanager.reports;
public enum ReportType {
 PATIENTS("Pacientes registrados","REPORT_PATIENTS"), CONSULTATIONS("Consultas","REPORT_CLINICAL"),
 APPOINTMENTS("Citas","REPORT_APPOINTMENTS"), VACCINES("Vacunas aplicadas","REPORT_CLINICAL"),
 MEDICINES("Medicamentos vendidos","REPORT_MEDICINES"), INVENTORY("Inventario al corte","REPORT_INVENTORY"),
 EXPIRING("Próximos a caducar","REPORT_INVENTORY"), SALES("Ventas","REPORT_FINANCE"),
 INCOME("Ingresos cobrados","REPORT_FINANCE"), EXPENSES("Gastos registrados","REPORT_FINANCE"),
 PERFORMANCE("Actividad por veterinario","REPORT_STAFF");
 public final String label,permission;
 ReportType(String label,String permission){this.label=label;this.permission=permission;}
}
