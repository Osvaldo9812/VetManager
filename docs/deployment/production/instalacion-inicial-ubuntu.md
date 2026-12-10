# Instalación inicial — Ubuntu Server

## 0. Condición previa

Esta es una guía para ejecutar **después** de autorizar servidor, dominio, release y responsables. Los bloques Linux no se ejecutaron en el equipo Windows ni en un servidor real. Sustituir todos los ejemplos reservados. Usar staging con datos ficticios; no copiar pacientes reales para aceptación.

Registrar Ubuntu/arquitectura, almacenamiento cifrado, consola de recuperación del proveedor y snapshot de configuración inicial. No reutilizar volúmenes o carpetas de otra aplicación. Revisar [aceptación](aceptacion-y-decisiones.md) y riesgos de fase 30 antes de abrir 443 al público.

## 1. Usuarios, SSH y sistema

Desde una sesión administrativa autorizada:

```bash
lsb_release -ds
dpkg --print-architecture
sudo apt-get update
sudo apt-get upgrade
sudo apt-get install ca-certificates curl openssh-server ufw acl openssl python3 jq restic certbot dnsutils
sudo adduser operador
sudo usermod -aG sudo operador
sudo useradd --system --home /srv/vetmanager --shell /usr/sbin/nologin vetdeploy
```

Los dos primeros comandos registran plataforma. update/upgrade aplican paquetes revisados: planificar reinicio si se actualiza kernel. install prepara herramientas de operación, no instala Java/Node globales. operador es un ejemplo de cuenta personal; configurar llave pública desde la estación confiable y probar **otra sesión** antes de endurecer SSH. vetdeploy es una identidad técnica sin login; no recibe control del daemon. No compartir cuentas personales ni copiar claves privadas.

Propuesta de drop-in /etc/ssh/sshd_config.d/00-vetmanager.conf:

```text
PermitRootLogin no
PasswordAuthentication no
KbdInteractiveAuthentication no
PubkeyAuthentication yes
X11Forwarding no
MaxAuthTries 3
```

No desactivar el mecanismo vigente antes de verificar llave, sudo y consola de recuperación. Evaluar MFA/SSO antes de desactivar keyboard-interactive si lo utiliza. El prefijo 00 evita que un valor previo de cloud-init gane por orden de lectura; confirmar valores efectivos, no asumirlos:

```bash
sudo sshd -t
sudo sshd -T
sudo systemctl reload ssh
```

-t valida sintaxis, -T muestra configuración efectiva y reload aplica sin cerrar la sesión actual. Mantenerla abierta hasta comprobar un nuevo acceso. [Ubuntu recomienda minimizar servicios y mantener actualizaciones](https://ubuntu.com/server/docs/explanation/security/security_suggestions/).

## 2. Firewall y red del proveedor

Primero permitir la IP/VPN administrativa correcta; 198.51.100.10/32 es un ejemplo reservado:

```bash
sudo ufw default deny incoming
sudo ufw default allow outgoing
sudo ufw allow from 198.51.100.10/32 to any port 22 proto tcp
sudo ufw allow 80/tcp
sudo ufw allow from 198.51.100.0/24 to any port 443 proto tcp
sudo ufw enable
sudo ufw status verbose
```

enable solo tras verificar la regla SSH y la consola alternativa. 198.51.100.0/24 representa una red staff/VPN de ejemplo, no una red real. Publicar 443 a todo Internet exige aprobación específica de los riesgos de fase 30. Replicar política en security group/firewall del proveedor: 22 solo desde administración, 80 público para ACME y 443 solo desde staff/VPN/monitores aprobados; nada de 3306/33060/8080/8443/2375/2376. No publicar daemon Docker TCP. No añadir AAAA sin configurar también IPv6/firewall/rutas.

**UFW solo no basta para puertos Docker publicados**, que pueden evitar sus reglas. La defensa es publicar únicamente 80/443 y comprobar acceso externo, además del firewall del proveedor; si se añaden restricciones de forwarding, revisar backend iptables/nftables y DOCKER-USER con operación. No configurar iptables=false a ciegas. [Advertencia oficial Docker](https://docs.docker.com/engine/network/packet-filtering-firewalls/), [firewall Ubuntu](https://documentation.ubuntu.com/security/security-features/network/firewall/).

## 3. Docker Engine y Compose

En un host nuevo sin instalaciones conflictivas, configurar el repositorio APT oficial. Si ya hay Docker/containerd, inventariar primero; no desinstalarlos ni purgar datos automáticamente.

```bash
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
. /etc/os-release
sudo tee /etc/apt/sources.list.d/docker.sources >/dev/null <<EOF
Types: deb
URIs: https://download.docker.com/linux/ubuntu
Suites: ${UBUNTU_CODENAME:-$VERSION_CODENAME}
Components: stable
Architectures: $(dpkg --print-architecture)
Signed-By: /etc/apt/keyrings/docker.asc
EOF
sudo apt-get update
apt-cache madison docker-ce
```

La clave docker.asc es **pública**, no un secreto. Elegir y registrar una versión estable que exista para docker-ce **y** docker-ce-cli en madison. Definir VET_DOCKER_VERSION con ese valor real y ejecutar:

```bash
sudo apt-get install "docker-ce=$VET_DOCKER_VERSION" "docker-ce-cli=$VET_DOCKER_VERSION" containerd.io docker-buildx-plugin docker-compose-plugin
```

No usar curl|sh ni una versión inventada. Registrar también versiones de los plugins instalados. Habilitar y comprobar:

```bash
sudo systemctl enable --now docker
sudo docker version
sudo docker compose version
```

Exigir Compose >=2.24.4 por !override. [Instalación oficial Ubuntu](https://docs.docker.com/engine/install/ubuntu/). No agregar operadores sin control al grupo docker: [ese acceso equivale a privilegios root](https://docs.docker.com/engine/install/linux-postinstall/). Las guías usan sudo; la automatización debe limitarse a scripts root-owned revisados. No se afirma rootless ni aislamiento frente al administrador del host.

## 4. Release, secretos, DNS y certificado

Preparar /srv/vetmanager/releases/<release-id> con bundle verificado: Compose base, infra/production, init MySQL y manifiesto de digests/migraciones aprobado. No construir desde una rama mutable en el host. Crear enlace root-owned /srv/vetmanager/current hacia esa release; conservar la anterior.

```bash
sudo install -d -m 0750 /srv/vetmanager/releases
sudo install -d -m 0700 /etc/vetmanager /etc/vetmanager/secrets /etc/vetmanager/docker-auth
sudo install -d -m 0755 /var/lib/vetmanager/acme
```

El bundle no contiene claves. Instalar production.env/site.conf y secretos mediante [guía de permisos y TLS](secretos-dns-https.md). Usar registry con token read-only protegido y helper de credenciales; no password en argumentos. Completar VET_*_IMAGE con referencias registry/...@sha256:<digest real>, no tags ni ceros. Escanear artefactos/SBOM y verificar firma/digests en staging.

Crear A del dominio hacia IP aprobada, esperar propagación y verificar desde fuera del servidor. Obtener certificado HTTP-01 con proxy temporal según la guía TLS. No activar la aplicación con certificado ficticio/autofirmado. No se realizó ningún cambio DNS ni solicitud ACME en esta fase.

## 5. Comandos de despliegue revisables

Desde la release, usar una función Bash para no mezclar proyectos:

```bash
prod() {
  sudo env DOCKER_CONFIG=/etc/vetmanager/docker-auth docker compose --project-directory "$PWD"     --env-file /etc/vetmanager/production.env     -f docker-compose.yml -f infra/production/compose.production.yml "$@"
}
prod config --quiet
prod pull
prod up -d --no-build --pull never --wait --wait-timeout 180 mysql
# PUNTO DE CONTROL: aprobación de SQL no destructivo y respaldo verificable.
prod --profile tools run --rm --no-build migrate
# Solo en esquema inicial sin ADMIN; nunca repetir para actualizar.
prod --profile tools run --rm --no-build bootstrap
prod up -d --no-build --pull never --wait --wait-timeout 240 backend frontend proxy
prod ps
```

config valida; pull descarga los digests aprobados; up --no-build evita compilar/desviar artefactos; --pull never impide una selección nueva durante promoción; --wait espera salud. migrate usa credencial DDL separada y no ejecuta clean/baseline. Revisar las 21 migraciones existentes para instalación vacía y cualquier pendiente; no permitir migraciones destructivas. bootstrap crea ADMIN técnico con secreto inicial, sin añadirle roles clínicos. up no publica MySQL. No usar --profile tools con up normal.

MySQL inicializa usuarios solo en directorio vacío. Reutilizar otro volumen o cambiar un archivo de contraseña no convierte ni rota usuarios. Si falla un paso, detener promoción y diagnosticar; no borrar datos ni ejecutar repair para forzar éxito.

## 6. Cierre de instalación

Validar desde estación externa sin -k: HTTPS/cadena/hostname, redirección, rutas Angular, login/logout ficticio, RBAC y API readiness. Escanear que solo 80/443 y SSH restringido estén accesibles. Configurar [backups](backups-y-restauracion.md) y [monitoreo/logs](monitoreo-y-logs.md), restaurar una copia cifrada sintética y dejar evidencia antes de aprobar producción. Cambiar secreto bootstrap mediante proceso controlado y usar cuentas personales; no conceder permisos extra para ocultar un 403 esperado.
