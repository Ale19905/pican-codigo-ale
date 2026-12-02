#!/usr/bin/env bash
# PICAN 1.0.0 — preparación local, Ubuntu 24.04 LTS.
set -Eeuo pipefail
umask 077
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
SQL="$ROOT/instalacion/sql"
HOME_CONF="$HOME/PICAN"
BUILD=1; OPEN=1
fail() { printf '\nERROR: %s\n' "$*" >&2; exit 1; }
trap 'printf "\nPreparacion interrumpida (linea %s). No se borraron bases. Revisa el mensaje y vuelve a ejecutar.\n" "$LINENO" >&2' ERR
for arg in "$@"; do
  case "$arg" in
    --solo-bd) BUILD=0; OPEN=0 ;;
    --no-abrir) OPEN=0 ;;
    --ayuda|-h|--help) echo 'Uso: bash instalar-ubuntu.sh [--solo-bd | --no-abrir]'; exit 0 ;;
    *) fail "Opcion desconocida: $arg" ;;
  esac
done
[[ $EUID -ne 0 ]] || fail 'Ejecuta como tu usuario normal, sin sudo delante del script.'
[[ -f "$ROOT/pom.xml" ]] || fail 'Copia este instalador en la raiz del repositorio, junto a pom.xml.'
for f in 01_cargar_central.sql 02_cargar_ueb.sql verificar.sql; do [[ -f "$SQL/$f" ]] || fail "Falta instalacion/sql/$f"; done
command -v apt-get >/dev/null && command -v sudo >/dev/null || fail 'Se necesita Ubuntu/Debian con apt y sudo.'
# El instalador usa el servidor local y no variables de un servidor externo.
for v in PICAN_DB_URL PICAN_DB_USUARIO PICAN_DB_CONTRASENA; do [[ ! -v $v ]] || fail "Desactiva $v antes de ejecutar el instalador (unset $v)."; done
unset PGHOST PGHOSTADDR PGPORT PGDATABASE PGUSER PGPASSWORD PGSERVICE PGSERVICEFILE PGOPTIONS
export PGCLIENTENCODING=UTF8
printf '\n[1/5] Requisitos del sistema\n'
packages=()
command -v psql >/dev/null && command -v pg_lsclusters >/dev/null && id postgres >/dev/null 2>&1 || packages+=(postgresql postgresql-client)
# Instala el servidor si solo existe el cliente/pg-common.
if command -v pg_lsclusters >/dev/null && [[ -z $(pg_lsclusters --no-header) ]]; then packages+=(postgresql); fi
if (( BUILD )); then
  [[ -x /usr/lib/jvm/java-21-openjdk-$(dpkg --print-architecture)/bin/jpackage ]] || packages+=(openjdk-21-jdk)
  command -v mvn >/dev/null || packages+=(maven)
  # GTK para JavaFX. Ubuntu 24.04 usa la variante t64; 22.04 usa el nombre anterior.
  if ! dpkg-query -W -f='${Status}' libgtk-3-0t64 2>/dev/null | grep -q 'install ok installed' && ! dpkg-query -W -f='${Status}' libgtk-3-0 2>/dev/null | grep -q 'install ok installed'; then
    if apt-cache show libgtk-3-0t64 2>/dev/null | grep -q '^Package:'; then packages+=(libgtk-3-0t64); else packages+=(libgtk-3-0); fi
  fi
fi
sudo -v
if ((${#packages[@]})); then sudo apt-get update; sudo apt-get install -y "${packages[@]}"; fi
if ! pg_isready -q -h 127.0.0.1 -p 5432; then sudo service postgresql start; fi
pg_isready -q -h 127.0.0.1 -p 5432 || fail 'PostgreSQL no responde en 127.0.0.1:5432. Comprueba pg_lsclusters.'
admin() { (cd /tmp && sudo -u postgres -- psql -X -w -h /var/run/postgresql -p 5432 -d postgres -v ON_ERROR_STOP=1 "$@"); }
admin -Atqc 'SELECT 1' >/dev/null || fail 'No se pudo acceder al PostgreSQL local como postgres.'
printf '\n[2/5] Usuario tecnico y configuracion privada\n'
mkdir -p "$HOME_CONF"
# No sobrescribir configuraciones existentes: solo admitir formato local sencillo.
local_config="$HOME_CONF/configuracion.properties"; repo_config="$ROOT/configuracion.properties"
read_config() {
  local file="$1" url user password
  url=$(sed -n 's/^db\.url=//p' "$file" | tr -d '\r'); user=$(sed -n 's/^db\.usuario=//p' "$file" | tr -d '\r'); password=$(sed -n 's/^db\.contrasena=//p' "$file" | tr -d '\r')
  [[ $url =~ ^jdbc:postgresql://(localhost|127\.0\.0\.1):5432/pican_(central|ueb_01)$ && $user == pican_app && $password =~ ^[a-zA-Z0-9_.@!+\-]+$ ]] || fail "Configuracion existente incompatible: $file. No se sobrescribe."
  if [[ -n ${SECRET:-} && $SECRET != "$password" ]]; then fail 'Las dos configuraciones tienen contrasenas diferentes. No se sobrescriben.'; fi
  SECRET=$password
}
SECRET=''
[[ ! -e "$local_config" ]] || read_config "$local_config"
[[ ! -e "$repo_config" ]] || read_config "$repo_config"
role_exists=$(admin -Atqc "SELECT 1 FROM pg_roles WHERE rolname='pican_app'")
if [[ -z $SECRET ]]; then
  if [[ $role_exists == 1 ]]; then
    fail 'Ya existe pican_app y no hay configuracion local compatible. Conserva tu configuracion anterior o usa una instalacion limpia; no se cambia la contrasena existente.'
  fi
  SECRET=$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')
fi
write_config() {
  local f="$1"
  if [[ ! -e "$f" ]]; then
    (set -o noclobber; printf 'db.url=jdbc:postgresql://127.0.0.1:5432/pican_central\ndb.usuario=pican_app\ndb.contrasena=%s\n' "$SECRET" > "$f")
  fi
  chmod 600 "$f"
}
# Guardar la clave antes de crear el rol para poder reintentar si se interrumpe.
write_config "$local_config"; write_config "$repo_config"
if [[ $role_exists != 1 ]]; then
  printf "CREATE ROLE pican_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD '%s';\n" "$SECRET" | admin -q
fi
appsql() { local db="$1"; shift; PGPASSWORD="$SECRET" psql -X -w -h 127.0.0.1 -p 5432 -U pican_app -d "$db" -v ON_ERROR_STOP=1 "$@"; }
# Verificar autenticacion TCP real antes de crear bases.
appsql postgres -Atqc 'SELECT 1' >/dev/null || fail 'La clave de pican_app no funciona o PostgreSQL no permite la conexion TCP local.'
printf '\n[3/5] Preparar Central y UEB\n'
prepare_db() {
  local db="$1" script="$2" exists tables owner
  exists=$(admin -Atqc "SELECT 1 FROM pg_database WHERE datname='$db'")
  if [[ $exists != 1 ]]; then admin -qc "CREATE DATABASE $db OWNER pican_app"; fi
  owner=$(admin -Atqc "SELECT pg_get_userbyid(datdba) FROM pg_database WHERE datname='$db'")
  tables=$(appsql "$db" -Atqc "SELECT count(*) FROM pg_catalog.pg_tables WHERE schemaname='public'")
  if [[ $tables == 0 ]]; then
    [[ $owner == pican_app ]] || fail "$db esta vacia pero no pertenece a pican_app; no se altera su propietario automaticamente."
    appsql "$db" -f "$SQL/$script"
  else
    printf '%s ya contiene tablas; se conserva sin recargar.\n' "$db"
  fi
  appsql "$db" -f "$SQL/verificar.sql"
}
prepare_db pican_central 01_cargar_central.sql
prepare_db pican_ueb_01 02_cargar_ueb.sql
# Mantener los perfiles que el usuario hubiera guardado. Crear solo si faltan.
for f in "$HOME_CONF/instalaciones.properties" "$ROOT/instalaciones.properties"; do
  if [[ ! -e "$f" ]]; then
    (set -o noclobber; printf 'cantidad=2\nperfil.1.nombre=Dirección Central\nperfil.1.base=pican_central\nperfil.2.nombre=UEB 01\nperfil.2.base=pican_ueb_01\n' > "$f")
  else
    printf 'Se conserva el selector existente: %s\n' "$f"
    grep -q '=pican_central' "$f" && grep -q '=pican_ueb_01' "$f" || printf 'Aviso: agrega las conexiones faltantes desde el selector.\n'
  fi
  chmod 600 "$f"
done
unset SECRET
printf '\n[4/5] Aplicacion\n'
if (( BUILD )); then
  export JAVA_HOME="/usr/lib/jvm/java-21-openjdk-$(dpkg --print-architecture)"
  [[ -x "$JAVA_HOME/bin/jpackage" ]] || fail 'No se encontro jpackage de JDK 21.'
  export PATH="$JAVA_HOME/bin:$PATH"
  (cd "$ROOT" && mvn -B clean package -Pdistribucion -Dmaven.test.skip=true)
  [[ -x "$ROOT/target/distribucion/PICAN/bin/PICAN" ]] || fail 'No se genero el ejecutable Linux.'
fi
printf '\n[5/5] Preparacion terminada.\n'
printf 'Configuracion local: %s\n' "$HOME_CONF"
printf 'Bases: pican_central y pican_ueb_01. Los administradores internos se crean en el asistente de PICAN.\n'
if (( BUILD )); then
  printf 'Ejecutable: %s\n' "$ROOT/target/distribucion/PICAN/bin/PICAN"
  if (( OPEN )); then
    if [[ -n ${DISPLAY:-}${WAYLAND_DISPLAY:-} ]]; then exec "$ROOT/target/distribucion/PICAN/bin/PICAN"; else printf 'No hay sesion grafica; abre el ejecutable desde Ubuntu Desktop.\n'; fi
  fi
fi
