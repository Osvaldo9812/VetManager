# Estructura propuesta de carpetas

Los árboles describen el proyecto al iniciar implementación. La estructura agrupa código por capacidad y mantiene pruebas cerca de sus responsables. Añadir subcarpetas al primer uso.

~~~text
vet/
├── docs/
│   ├── design/
│   └── architecture/
├── frontend/
│   ├── angular.json
│   ├── package.json
│   ├── tsconfig.json
│   ├── Dockerfile
│   ├── public/
│   │   └── marca/
│   ├── src/
│   │   ├── index.html
│   │   ├── main.ts
│   │   ├── styles/
│   │   │   ├── tokens/
│   │   │   └── material/
│   │   └── app/
│   │       ├── app.config.ts
│   │       ├── app.routes.ts
│   │       ├── shell/                # Header, sidebar y layout
│   │       ├── core/
│   │       │   ├── session/
│   │       │   ├── routing/
│   │       │   ├── http/
│   │       │   └── errors/
│   │       ├── shared/
│   │       │   ├── ui/
│   │       │   └── validation/
│   │       └── features/
│   │           ├── acceso/
│   │           ├── dashboard/
│   │           ├── propietarios/
│   │           ├── mascotas/
│   │           ├── agenda/
│   │           ├── clinica/          # Expediente, consulta y prevención
│   │           ├── inventario/
│   │           ├── ventas/           # Incluye dispensación
│   │           ├── caja/
│   │           ├── reportes/
│   │           ├── usuarios/
│   │           └── configuracion/
│   └── e2e/
├── backend/
│   ├── pom.xml
│   ├── mvnw
│   ├── .mvn/
│   ├── Dockerfile
│   └── src/
│       ├── main/
│       │   ├── java/com/vetmanager/
│       │   │   ├── VetManagerApplication.java
│       │   │   ├── platform/
│       │   │   │   ├── http/         # Problem Details y correlación
│       │   │   │   ├── security/     # Filtros y configuración técnica
│       │   │   │   └── observability/
│       │   │   └── modules/
│       │   │       ├── identidad/
│       │   │       ├── propietarios/
│       │   │       ├── mascotas/
│       │   │       ├── agenda/
│       │   │       ├── clinica/
│       │   │       ├── inventario/
│       │   │       ├── ventas/
│       │   │       ├── caja/
│       │   │       ├── configuracion/
│       │   │       ├── dashboard/
│       │   │       ├── reportes/
│       │   │       └── auditoria/
│       │   └── resources/
│       │       ├── application.yml
│       │       └── db/migration/
│       └── test/
│           ├── java/com/vetmanager/
│           │   ├── architecture/
│           │   ├── integration/
│           │   └── modules/
│           └── resources/
├── contracts/
│   └── openapi/
└── deploy/
    ├── compose.yaml
    ├── proxy/
    └── runbooks/
~~~

## Ejemplo dentro de cada capacidad

~~~text
frontend/src/app/features/agenda/
├── agenda.routes.ts
├── pages/
├── ui/
├── forms/
├── state/
└── data-access/     # DTOs y cliente HTTP
backend/src/main/java/com/vetmanager/modules/agenda/
├── api/             # Controladores y DTOs HTTP
├── application/
│   ├── contracts/   # Contratos visibles para otros módulos
│   ├── usecases/
│   └── ports/       # Puertos usados por los casos de uso
├── domain/          # Estados y reglas
└── infrastructure/
    └── persistence/
~~~

Pruebas unitarias Angular junto al archivo con sufijo .spec.ts. Pruebas Java en el paquete equivalente bajo src/test, con integración transversal separada. Contrato OpenAPI versionado junto a frontend y backend para revisar cambios de extremo a extremo. La proximidad facilita cambios por área; a cambio, hacen falta controles de imports y convenciones de nombres para sostener los límites. El paquete Java y Maven son propuestas para revisar con el equipo.
