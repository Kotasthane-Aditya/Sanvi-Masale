#!/usr/bin/env bash
# Runs the client demo: API with sample Sanvi Masale data, plus the three portals.
# Uses its own database (sanvi_demo), so the development database is left alone.
# Usage: ./scripts/demo.sh        (stop with Ctrl+C)
set -euo pipefail
cd "$(dirname "$0")/.."

[ -f .env ] || { echo "Missing .env. Copy .env.example to .env and fill it in."; exit 1; }
if ! grep -qE '^DEMO_PASSWORD=.{8,}' .env; then
  sed -i '/^DEMO_PASSWORD=/d' .env
  printf '\nDEMO_PASSWORD=Sanvi-%s\n' "$(od -An -N4 -tx1 /dev/urandom | tr -d ' \n')" >> .env
fi
set -a; . ./.env; set +a

port_busy() { (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null; }

if port_busy 8080; then
  echo "Port 8080 is already in use. Stop the other API first, then run this again."
  exit 1
fi

# Same server and credentials as DB_URL, different database.
server="${DB_URL#jdbc:postgresql://}"
server="${server%%/*}"
db_host="${server%%:*}"
db_port="${server##*:}"
export PGPASSWORD="$DB_PASSWORD"
if ! psql -h "$db_host" -p "$db_port" -U "$DB_USERNAME" -d postgres -Atc "select datname from pg_database" | grep -qx sanvi_demo; then
  echo "Creating database sanvi_demo..."
  psql -h "$db_host" -p "$db_port" -U "$DB_USERNAME" -d postgres -qc "create database sanvi_demo"
fi

export DB_URL="jdbc:postgresql://$server/sanvi_demo"
export SERVER_PORT=8080 APP_ENV=local DEMO_MODE=true CHECKOUT_COD_ENABLED=true
# The portals do not refresh tokens yet, so keep a sign-in valid for a working day.
export JWT_ACCESS_TTL_SECONDS=28800
# Sample delivery charges; replace with the client's real ones.
export CHECKOUT_FLAT_SHIPPING_FEE=49.00 CHECKOUT_FREE_SHIPPING_THRESHOLD=499.00

started=()
stop_portals() {
  for pid in ${started[@]+"${started[@]}"}; do kill -TERM -- "-$pid" 2>/dev/null || true; done
}
trap stop_portals EXIT

port=3000
for portal in customer admin warehouse; do
  if port_busy "$port"; then
    echo "Port $port is in use, assuming the $portal portal is already running."
  else
    [ -d "apps/$portal-portal/node_modules" ] || npm --prefix "apps/$portal-portal" ci
    setsid npm --prefix "apps/$portal-portal" run dev &
    started+=("$!")
  fi
  port=$((port + 1))
done

cat <<INFO

  Shop        http://localhost:3000   customer@sanvi.local
  Admin       http://localhost:3001   admin@sanvi.local
  Warehouse   http://localhost:3002   warehouse@sanvi.local
  Password for all three: DEMO_PASSWORD in .env

INFO

cd backend
./mvnw -B -q spring-boot:run
