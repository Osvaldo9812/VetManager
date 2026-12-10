# Matriz de riesgos

Escala interna: probabilidad (P) e impacto (I) de 1 a 5; 1–4 bajo, 5–9 medio, 10–16 alto, 17–25 crítico. No equivale a CVSS de un proveedor. Estado «corregido» se limita al código y a las pruebas indicadas; no acredita el despliegue.

| ID | Hallazgo / amenaza | P×I inicial | Tratamiento y residual | Estado / responsable |
|---|---|---:|---|---|
| S30-01 | Rate limiting parcial; refresh y solicitudes previas al controller sin cuota | 4×3=12 | Filtro temprano, cuotas y mapa acotado; conservar login por cuenta/IP. IP distribuida/proxy y reinicios requieren edge compartido. | Código corregido; operación pendiente, infraestructura |
| S30-02 | Hibernate puede registrar valor de clave duplicada personal | 4×4=16 | Logger SQL de restricciones/bind desactivado; errores públicos sanitizados y prueba de captura. Evitar DEBUG SQL en operación. | Corregido, backend |
| S30-03 | Accesos/denegaciones clínicos sin auditoría técnica uniforme | 3×4=12 | Tabla y filtro HTTP, protección AUDIT_READ y mínimos de datos. No reemplaza auditoría clínica. | Corregido, backend |
| S30-04 | Pérdida o manipulación del log por avería/DBA | 3×4=12 | Alerta sanitizada si falla append; no revertir operación ya confirmada. Hace falta monitor y copia externa inmutable. | Abierto alto, operación/seguridad |
| S30-05 | Avisos críticos Vitest/herramientas de desarrollo | 3×5=15 | Vitest/coverage 4.1.12; npm audit después sin críticos ni altos. No exponer test UI/servidores de desarrollo. | Corregido para avisos críticos, desarrollo |
| S30-06 | Avisos Java de Tomcat/Jackson/Log4j/Commons | 3×4=12 | Actualizaciones de mantenimiento, regresión y nuevo OSV. No se realiza salto de Boot 3 a 4. | Parches aplicados, backend |
| S30-07 | Dos avisos de Spring 6.2.19 sin parche OSS en rama | 2×3=6 | No se usan XsltView ni SSE de fragmentos. Prohibir introducirlos sin revisar; soporte empresarial o migración requiere decisión. | Residual condicionado, arquitectura |
| S30-08 | Avisos npm moderados transitivos de tooling | 2×3=6 | Conservar compatibilidad, no downgrade forzado de Angular CLI; registrar y revisar upgrades. No son dependencias runtime del bundle según audit omit dev. | Abierto medio, desarrollo |
| S30-09 | CSP ausente en build / ejecución de contenido no confiable | 3×4=12 | CSP automática por hashes y E2E de HTML como texto/script bloqueado; headers en origen de SPA pendientes de despliegue. | Corregido en build; operación pendiente |
| S30-10 | Logout fallido conserva token en memoria | 3×3=9 | Limpieza local en finalize y prueba de fallo 503; cookie remota no puede revocarse offline. Confirmar revocación o cerrar navegador en equipo compartido. | Mitigado, frontend/operación |
| S30-11 | JSON costoso antes de validar DTO | 3×3=9 | Límites HTTP de profundidad, números, cadenas y documento; no afectar catálogo SAT local. Edge debe acotar también tamaño/tiempos. | Código corregido, operación pendiente |
| S30-12 | Adjuntos con contenido malicioso no detectado por firma | 3×4=12 | Tipos/tamaño/descarga protegida; firmas no son antivirus. Cuarentena y análisis antes de uso externo pendientes. | Abierto alto, seguridad |
| S30-13 | Respaldo productivo sin evidencia de recuperación | 3×5=15 | Drill aislado cifrado; plan de KMS, copia externa, retención y ensayo con volumen representativo. | Laboratorio verificado; operación pendiente |
| S30-14 | Cuenta runtime con permisos DDL y secretos migradores | 3×4=12 | Configuración separable; ejecutar Flyway en pipeline privado y DML mínimo en runtime. No se desplegaron grants. | Abierto alto, infraestructura |
| S30-15 | Aviso/ARCO/retención/contratos e incidentes sin proceso aprobado | 3×4=12 | Documento de revisión mexicana con fuentes oficiales y responsables; no presumir certificación legal. | Abierto alto, dirección/asesoría |
| S30-16 | Secretos fuera de archivos inspeccionados o en historial | 2×5=10 | Escaneo heurístico de código sin hallazgos; no cubre entorno/historial/nube. Gestor de secretos y escaneo continuo pendientes. | Revisión parcial, seguridad |
| S30-17 | Acceso administrativo con un único factor | 3×5=15 | Evaluar MFA y recuperación segura de cuentas; no se implementó un segundo factor en esta fase. | Abierto alto, dirección/seguridad |

Revisar antes de exposición pública los abiertos altos, el aislamiento de red/TLS y el manejo de incidentes. No aceptar automáticamente riesgos en nombre de la clínica. Cambios en alcance clínico, sucursales o integraciones requieren nueva revisión.
