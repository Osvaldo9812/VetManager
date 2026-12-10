# Secretos Linux, DNS y HTTPS

## Permisos y aprovisionamiento

El generador PowerShell de fase 31 es Windows-only: **no usarlo en Ubuntu ni ampliar permisos a todos**. Preparar secretos desde un gestor/PKI aprobado. Para un entorno nuevo, un administrador puede generar los seis valores aleatorios con openssl en un directorio vacío, umask 077 y noclobber; MySQL exige los valores URL-safe de init-users.sh. JWT usa Base64 estándar de 32 bytes; no copiar la clave de staging. No imprimir valores ni guardar archivos en la release/Git.

La plantilla initialize-secrets.example.sh implementa esa creación solo en Linux/root, comprueba rootful sin userns, exige directorio vacío y no imprime valores. Revisarla e instalarla root-owned antes de ejecutarla con autorización; no es una rotación ni recupera credenciales de una base existente.

Archivos root-owned bajo /etc/vetmanager/secrets, directorio 0700 y ficheros 0600. Sobre Docker rootful sin remapeo de UID, añadir **solo** ACL de lectura a los UID de los consumidores:

| Archivo | ACL de lectura adicional |
|---|---|
| db_root_password, db_backup_password | UID 999, inicializador/MySQL |
| db_app_password, db_migrator_password | UID 999 y 10001 |
| jwt_key, bootstrap_password | UID 10001 |
| tls.crt, tls.key | UID 101 |

Ejemplos para archivos ya aprovisionados, sin cambiar propietarios de volúmenes:

```bash
sudo chmod 0700 /etc/vetmanager/secrets
sudo chmod 0600 /etc/vetmanager/secrets/db_app_password
sudo setfacl -m u:999:r,u:10001:r /etc/vetmanager/secrets/db_app_password
sudo getfacl /etc/vetmanager/secrets/db_app_password
```

Aplicar el patrón por archivo según tabla; no un chmod global legible. La máscara ACL puede mostrar bits de grupo en stat, pero group:: y other:: siguen sin acceso; getfacl revela los lectores efectivos. El directorio raíz privado impide atravesarlo a usuarios del host. Docker monta cada fichero solo al servicio autorizado. La [referencia de secretos de Compose](https://docs.docker.com/reference/compose-file/services/#secrets) advierte de las limitaciones uid/gid/mode con archivos montados; verificar los UID reales y lectura desde contenedor. En rootless/userns-remap se necesitan UID mapeados/proveedor compatible y otro ensayo, no relajar permisos. Docker/host root puede leer secretos: no son un KMS cifrado.

Instalar production.env y site.conf root:root 0600, editados fuera del repositorio. Las variables de imágenes, origen y rutas no son secretos. Credenciales registry/restic y clave de repositorio van en almacén/archivo root-only separado. Nunca enviarlas por email, argumentos de proceso o logs. Rotar usuario SQL mediante procedimiento que cambie DB y consumidor coordinadamente; no regenerar todos los archivos sobre un volumen existente.

## Dominio y registros

Elegir un nombre real bajo control de la clínica. vet.example.com y 203.0.113.10 son **ejemplos reservados**, no valores desplegables. Crear A a la IPv4 autorizada; TTL bajo durante transición y volver al valor acordado al estabilizar. Solo crear AAAA después de probar IPv6 completo. Revisar CAA del dominio y restricciones del proveedor; un proxy/CDN agrega otra frontera y requiere diseño de IP real/CORS, no activarlo implícitamente.

Para DNS, desde la estación y el servidor comprobar `dig +short A DOMINIO_APROBADO`, `dig +short AAAA DOMINIO_APROBADO` y consultas al nameserver autoritativo. Son consultas, no crean registros. Comparar IP aprobada y ausencia de AAAA si no hay IPv6.

Comprobar resolución autoritativa y externa, acceso público a 80 y reglas del proveedor. El origen Angular/API es exactamente https://DOMINIO sin slash final; no necesita publicar 8080 ni usar CORS wildcard. Reemplazar cada vet.example.com en ambos archivos Nginx de ejemplo y en production.env/site.conf. No introducir un dominio no aprobado en un certificado.

## Obtención inicial sin certificado autofirmado

Certbot se ejecuta en host; Nginx sigue en contenedor. HTTP-01 requiere puerto 80 para el challenge público. [Let's Encrypt explica el challenge](https://letsencrypt.org/docs/challenge-types/).

Instalar Nginx HTTP-only revisado como /etc/vetmanager/nginx.acme-bootstrap.conf, modo 0644 (solo configuración pública). La carpeta ACME tiene contenido público, **nunca claves**. Primero descargar imagen proxy aprobada; desde la release:

```bash
sudo env DOCKER_CONFIG=/etc/vetmanager/docker-auth docker compose --env-file /etc/vetmanager/production.env  -f docker-compose.yml -f infra/production/compose.production.yml  -f infra/production/compose.acme-bootstrap.yml up -d --no-build --no-deps proxy
```

La última capa elimina dependencias, secretos TLS y puerto 443: no arranca aplicación ni MySQL. Sirve challenge y devuelve 503 para lo demás. Luego, con dominio/email reales y términos revisados:

```bash
sudo certbot certonly --webroot -w /var/lib/vetmanager/acme  -d DOMINIO_APROBADO --email CORREO_OPERATIVO --agree-tos
```

Ese comando realiza una solicitud real a la autoridad: **no se ejecutó aquí**. Confirmar éxito/cadena/nombre antes de seguir; usar staging ACME para ensayar emisión sin publicar como certificado válido. No instalar el certificado staging en producción.

Instalar el hook revisado como /usr/local/sbin/vetmanager-install-certificate root:root 0700 y enlazarlo/instalarlo en renewal-hooks/deploy de Certbot. Configurar site.conf con dominio, enlace de release y rutas. Para la primera copia, usar VET_CERT_INSTALL_ONLY=1 y RENEWED_LINEAGE/RENEWED_DOMAINS de la emisión real; no recreará proxy hasta el despliegue final de la guía inicial. El hook valida hostname, cadena, vigencia y correspondencia de clave, prepara ACL 101 y conserva/restaura par previo si falla la activación.

## Renovación y comprobación

```bash
sudo certbot renew --dry-run
sudo systemctl enable --now certbot.timer
sudo systemctl list-timers --all
```

Seguir el [procedimiento Certbot](https://eff-certbot.readthedocs.io/en/stable/using.html) compatible con el paquete instalado. dry-run comprueba renovación de ensayo, no demuestra por sí solo que el proxy sirva el certificado nuevo; no activar run-deploy-hooks contra certificados staging. Tras una renovación real, el hook recrea **solo proxy**, sin migrar ni tocar MySQL. Las monturas de archivos pueden retener un inode anterior: no basta con reemplazar el fichero y asumir recarga automática.

La topología de una réplica admite una interrupción breve al recrear proxy; programar y monitorizarla. Verificar externamente cadena/hostname/expiry servido y respuesta de aplicación. Alarmar fallo del hook, 21 días de vigencia y nivel crítico a siete; no fijar una vida de certificado asumida. Certbot puede renovar correctamente mientras el proxy sigue sirviendo uno viejo: comparar huellas/fechas del certificado servido y el emitido.
