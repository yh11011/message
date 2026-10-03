#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
git diff --quiet
git diff --cached --quiet
if [ -n "$(git ls-files --others --exclude-standard server web/src deploy)" ]; then
  echo 'Commit application source before publishing.' >&2
  exit 1
fi
server/.venv/bin/pytest -q server/tests
(cd web && npm ci && npm test && npm run build)
sudo cp -a web/dist/. /var/www/message.nex11.me/
sudo install deploy/nex11-message.service /etc/systemd/system/nex11-message.service
sudo install deploy/message.nginx.conf /etc/nginx/sites-available/message.nex11.me.conf
sudo nginx -t
sudo systemctl daemon-reload
sudo systemctl restart nex11-message
sudo systemctl reload nginx
git rev-parse HEAD | sudo tee /var/www/message.nex11.me/revision.txt >/dev/null
curl --fail --retry 5 --retry-connrefused --retry-delay 1 https://message.nex11.me/api/v1/health
[ "$(curl -s -o /dev/null -w '%{http_code}' https://message.nex11.me/api/v1/inbox)" = 401 ]
