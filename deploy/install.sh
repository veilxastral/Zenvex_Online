#!/usr/bin/env bash
# Zenvex Online oyun sunucusu kurulumu (Ubuntu 22.04 / 24.04, root ile):
#   sudo ./install.sh
# Bu klasörde zenvex_server programı olmalı (GitHub Actions → "Oyun Sunucusu" çıktısı).
# Sorulanlar: Supabase servis anahtarı (Supabase → Project Settings → API Keys → service_role / secret).
# Ayarlar (isteğe bağlı): DOMAIN=oyun.ornek.com PORT=7787 HEALTH_PORT=7788 WEB=nginx|caddy|none
# Sunucudaki diğer projelere dokunmaz: dolu port ya da çalışan web sunucusu varsa durur ya da ona yalnız kendi dosyasını ekler.
# Alan adın yoksa sunucunun IP adresinden ücretsiz bir alan adı kullanılır: <ip>.sslip.io (HTTPS sertifikası otomatik).
set -euo pipefail
cd "$(dirname "$0")"
[ "$(id -u)" = 0 ] || { echo "root ile çalıştır: sudo ./install.sh"; exit 1; }
[ -x ./zenvex_server ] || { echo "zenvex_server programı bu klasörde yok"; exit 1; }

# arka uç adresi paketteki backend.properties dosyasından (depodaki tek adres dosyası)
SB_URL=${SB_URL:-$(sed -n 's/^SB_URL=//p' backend.properties | tr -d '\r')}
[ -n "$SB_URL" ] || { echo "SB_URL yok (backend.properties)"; exit 1; }

IP=$(curl -fsS https://api.ipify.org || hostname -I | awk '{print $1}')
DOMAIN=${DOMAIN:-$(echo "$IP" | tr '.' '-').sslip.io}
PORT=${PORT:-7787}; HEALTH_PORT=${HEALTH_PORT:-7788}
systemctl stop zenvex-server 2>/dev/null || true
for p in "$PORT" "$HEALTH_PORT"; do
  if ss -ltnH "sport = :$p" | grep -q .; then echo "Port $p başka bir programda. Başka port seç: PORT=… HEALTH_PORT=… ./install.sh"; exit 1; fi
done
# 80/443'ü kim kullanıyor? nginx varsa ona eklenir; başka bir şey varsa web kısmı elle yapılır
if [ -z "${WEB:-}" ]; then
  holder=$(ss -ltnpH "( sport = :80 or sport = :443 )" | grep -o '"[^"]*"' | head -1 | tr -d '"' || true)
  case "$holder" in "" | caddy) WEB=caddy ;; nginx) WEB=nginx ;; *) WEB=none; echo "80/443 portu '$holder' tarafından kullanılıyor: web ayarını elle yap." ;; esac
fi
if [ -z "${SB_SERVICE_KEY:-}" ]; then
  read -r -s -p "Supabase servis anahtarı (service_role): " SB_SERVICE_KEY; echo
fi

id zenvex >/dev/null 2>&1 || useradd --system --no-create-home --shell /usr/sbin/nologin zenvex
install -d /opt/zenvex /etc/zenvex
install -m 755 zenvex_server /opt/zenvex/zenvex_server
umask 077
cat > /etc/zenvex/server.env <<ENV
BIND=127.0.0.1:${PORT}
HEALTH_BIND=127.0.0.1:${HEALTH_PORT}
SB_URL=${SB_URL}
SB_SERVICE_KEY=${SB_SERVICE_KEY}
INTEREST_PX=3000
ENV
chmod 600 /etc/zenvex/server.env
install -m 644 zenvex-server.service /etc/systemd/system/zenvex-server.service
systemctl daemon-reload
systemctl enable --now zenvex-server

umask 022
if [ "$WEB" = nginx ]; then
  # yalnız bu oyunun dosyası eklenir; diğer siteler aynen kalır
  cat > /etc/nginx/conf.d/zenvex.conf <<NGINX
server {
    listen 80;
    server_name ${DOMAIN};
    location / {
        proxy_pass http://127.0.0.1:${PORT};
        proxy_http_version 1.1;
        proxy_set_header Upgrade \$http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host \$host;
        proxy_read_timeout 120s;
    }
}
NGINX
  nginx -t || { rm -f /etc/nginx/conf.d/zenvex.conf; echo "nginx ayarı kabul etmedi, geri alındı"; exit 1; }
  systemctl reload nginx
  echo "HTTPS sertifikası için: certbot --nginx -d ${DOMAIN}"
elif [ "$WEB" = caddy ]; then
  # HTTPS (wss://) için Caddy: sertifikayı kendisi alır ve yeniler
  if ! command -v caddy >/dev/null; then
    apt-get update -qq
    apt-get install -y -qq debian-keyring debian-archive-keyring apt-transport-https curl gnupg
    curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
    curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' > /etc/apt/sources.list.d/caddy-stable.list
    apt-get update -qq && apt-get install -y -qq caddy
  fi
  mkdir -p /etc/caddy/conf.d
  grep -q 'import /etc/caddy/conf.d/\*' /etc/caddy/Caddyfile 2>/dev/null || printf '\nimport /etc/caddy/conf.d/*.caddy\n' >> /etc/caddy/Caddyfile
  cat > /etc/caddy/conf.d/zenvex.caddy <<CADDY
${DOMAIN} {
    reverse_proxy 127.0.0.1:${PORT}
}
CADDY
  systemctl reload caddy || systemctl restart caddy
  if command -v ufw >/dev/null; then ufw allow 80/tcp >/dev/null; ufw allow 443/tcp >/dev/null; fi
fi

sleep 2
echo
echo "Kurulum tamam. Durum: curl -s 127.0.0.1:${HEALTH_PORT}"
echo "Oyun sunucusu adresi:  wss://${DOMAIN}"
echo "Oyunu bu sunucuya geçirmek için Supabase SQL düzenleyicisinde çalıştır (ya da Claude'a adresi söyle):"
echo "  update app_config set value = '{\"url\": \"wss://${DOMAIN}\"}' where key = 'game_server';"
