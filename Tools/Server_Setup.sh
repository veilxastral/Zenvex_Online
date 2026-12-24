#!/usr/bin/env bash
# Zenvex Online oyun sunucusu (Ubuntu 22.04 / 24.04, root ile). Actions → Server → Artifacts paketinin içinde gelir.
#   sudo ./Server_Setup.sh install    ilk kurulum (Supabase servis anahtarını sorar, depoya girmez)
#   sudo ./Server_Setup.sh update     yeni zenvex_server programını yerine koyar
# Ayarlar (isteğe bağlı): DOMAIN=oyun.ornek.com PORT=7787 HEALTH_PORT=7788 WEB=nginx|caddy|none
# Sunucudaki öteki projelere dokunmaz: dolu portta durur, çalışan nginx'e yalnız kendi dosyasını ekler.
# Alan adı yoksa sunucunun IP adresinden ücretsiz bir ad kullanılır: <ip>.sslip.io (HTTPS sertifikası otomatik).
set -euo pipefail
cd "$(dirname "$0")"
[ "$(id -u)" = 0 ] || { echo "root ile çalıştır: sudo ./Server_Setup.sh install"; exit 1; }
[ -x ./zenvex_server ] || { echo "zenvex_server programı bu klasörde yok"; exit 1; }

case "${1:-}" in
  update)
    install -m 755 zenvex_server /opt/zenvex/zenvex_server
    systemctl restart zenvex-server
    sleep 1 && curl -s "$(sed -n s/^HEALTH_BIND=//p /etc/zenvex/server.env)" && echo
    exit 0 ;;
  install) ;;
  *) sed -n '2,7p' "$0"; exit 1 ;;
esac

# arka uç adresi paketteki Backend.properties dosyasından (depodaki tek adres dosyası)
SB_URL=${SB_URL:-$(sed -n 's/^SB_URL=//p' Backend.properties | tr -d '\r')}
[ -n "$SB_URL" ] || { echo "SB_URL yok (Backend.properties)"; exit 1; }

IP=$(curl -fsS https://api.ipify.org || hostname -I | awk '{print $1}')
DOMAIN=${DOMAIN:-$(echo "$IP" | tr '.' '-').sslip.io}
PORT=${PORT:-7787}; HEALTH_PORT=${HEALTH_PORT:-7788}
systemctl stop zenvex-server 2>/dev/null || true
for p in "$PORT" "$HEALTH_PORT"; do
  if ss -ltnH "sport = :$p" | grep -q .; then echo "Port $p başka bir programda. Başka port seç: PORT=… HEALTH_PORT=… ./Server_Setup.sh install"; exit 1; fi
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
cat > /etc/systemd/system/zenvex-server.service <<'SERVICE'
[Unit]
Description=Zenvex Online oyun sunucusu
After=network-online.target
Wants=network-online.target

[Service]
EnvironmentFile=/etc/zenvex/server.env
ExecStart=/opt/zenvex/zenvex_server
Restart=always
RestartSec=2
User=zenvex
LimitNOFILE=65536
NoNewPrivileges=true
ProtectSystem=strict
ProtectHome=true

[Install]
WantedBy=multi-user.target
SERVICE
chmod 644 /etc/systemd/system/zenvex-server.service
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
