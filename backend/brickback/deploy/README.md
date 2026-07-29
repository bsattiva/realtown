# Brickback Deploy

This is the first-pass production deployment flow for a Linux host managed by
Terraform and GitLab CI.

## Step 1: Prepare the Linux Host

There are many Linux distributions, so the practical way to document this is by
package-manager family. For this project, the host only needs Docker, the Docker
Compose plugin, SSH access, and a deploy user that can run Docker.

### Debian / Ubuntu

```sh
sudo apt update
sudo apt install -y docker.io docker-compose-plugin
sudo systemctl enable --now docker
```

### RHEL Family

Use this for RHEL, Rocky Linux, AlmaLinux, CentOS Stream, and similar hosts:

```sh
sudo dnf install -y docker docker-compose-plugin
sudo systemctl enable --now docker
```

If your distro repositories do not provide `docker-compose-plugin`, install
Docker from the official Docker repository for that OS.

### Amazon Linux

```sh
sudo dnf install -y docker
sudo systemctl enable --now docker
```

If `docker compose version` is not available after installing Docker, install
the Compose plugin from the official Docker repository or choose an AMI that
includes it.

### SUSE / openSUSE

```sh
sudo zypper refresh
sudo zypper install -y docker docker-compose
sudo systemctl enable --now docker
```

Some SUSE variants package Compose as `docker-compose` instead of the newer
Docker Compose plugin. Verify with `docker compose version`; if only
`docker-compose version` works, update the host or install the Compose plugin.

### Arch Linux

```sh
sudo pacman -Syu --noconfirm docker docker-compose
sudo systemctl enable --now docker
```

### Shared User Setup

After Docker is installed, create the deploy user and give that user ownership
of the app directory:

```sh
sudo useradd -m -s /bin/bash deploy
sudo usermod -aG docker deploy
sudo mkdir -p /opt/brickback
sudo chown -R deploy:deploy /opt/brickback
```

Then log in as the deploy user and verify Docker works without `sudo`:

```sh
sudo -iu deploy
docker ps
docker compose version
```

If both commands work, the host is ready for GitLab to deploy into
`/opt/brickback`.

## Host Contract

Terraform should create the deploy directory and write the runtime env file
before GitLab starts the deploy job:

```sh
/opt/brickback/.env
```

The deploy job copies the Compose files into `/opt/brickback`, writes
`/opt/brickback/.image.env` with the image tags built by the pipeline, and runs:

```sh
APP_DIR=/opt/brickback /opt/brickback/deploy.sh
```

Terraform can remove `/opt/brickback/.env` after the containers are created.
Recreating containers later will need Terraform to recreate the env file first.

## Runtime Environment Variables

Use `.env.example` as the source of truth for the Terraform-created
`/opt/brickback/.env`. A production host needs values in these groups.

Public URLs and nginx:

```text
BASE_URL=https://example.com
APP_BASE_URL=example.com
SERVER_NAME=example.com www.example.com
HTTP_PORT_BIND=80
HTTPS_PORT_BIND=443
TLS_CERTIFICATE=/etc/letsencrypt/live/example.com/fullchain.pem
TLS_CERTIFICATE_KEY=/etc/letsencrypt/live/example.com/privkey.pem
STOP_HOST_NGINX=true
```

Database:

```text
DATABASE=<database-name>
POSTGRES_USER=<postgres-user>
POSTGRES_PASSWORD=<postgres-password>
DATA_USER=<postgres-user>
DATA_PASSWORD=<postgres-password>
DATA_HOST=postgres:5432
```

`POSTGRES_*` is used by the Postgres container. `DATA_*` is used by Spring
Boot to connect to that same database.

Keycloak:

```text
KEYCLOAK_ADMIN=admin
KEYCLOAK_PASSWORD=<initial-keycloak-master-admin-password>
KEYCLOAK_BROWSER_URL=https://example.com
CLIENT_SECRET=<spring-app-client-secret>
ADMIN_USER=admin
ADMIN_PASSWORD=<current-keycloak-master-admin-password>
EXTERNAL_URL=http://keycloak:8080
```

`KEYCLOAK_ADMIN` and `KEYCLOAK_PASSWORD` bootstrap the initial Keycloak master
admin user when Keycloak starts with empty data. `ADMIN_USER` and
`ADMIN_PASSWORD` are the credentials Spring Boot uses later to call the
Keycloak Admin API. If you change the Keycloak admin password, update
`ADMIN_PASSWORD` too.

Application secrets:

```text
ENC_SECRET_KEY=<encryption-secret>
```

Spring password-reset email:

```text
MAIL_FROM=info@example.com
MAIL_USER=info@example.com
MAIL_PASSWORD=<mailbox-password>
MAIL_HOST=smtp.example.com
MAIL_PORT=587
MAIL_STARTTLS_ENABLE=true
MAIL_SSL_ENABLE=false
```

For Fasthosts/Livemail, the values are typically:

```text
MAIL_FROM=info@example.com
MAIL_USER=info@example.com
MAIL_HOST=smtp.livemail.co.uk
MAIL_PORT=587
MAIL_STARTTLS_ENABLE=true
MAIL_SSL_ENABLE=false
```

Use the mailbox password, not the hosting account password, Keycloak admin
password, or application admin password.

Test cleanup endpoint:

```text
TEST_CLEANUP_ENABLED=false
TEST_CLEANUP_TOKEN=<long-random-secret>
```

Leave `TEST_CLEANUP_ENABLED=false` unless actively cleaning test accounts.

## GitLab Variables

Set these GitLab CI/CD variables:

```text
DEPLOY_HOST=your.server.example
DEPLOY_USER=deploy
DEPLOY_SSH_PRIVATE_KEY=<private key for DEPLOY_USER>
DEPLOY_PATH=/opt/brickback
PROD_E2E_BASE_URL=https://example.com
PROD_E2E_EMAIL=<production-smoke-test-email>
PROD_E2E_TEST_ADMIN_TOKEN=<TEST_CLEANUP_TOKEN from /opt/brickback/.env>
```

`DEPLOY_PATH` is optional; the pipeline defaults to `/opt/brickback`.
Set `DEPLOY_SSH_PRIVATE_KEY` as a GitLab **File** variable because OpenSSH
private keys contain whitespace and newlines.

Set `PROD_E2E_EMAIL` to a dedicated disposable test account. The smoke test
deletes this account before and after each run.

Set `PROD_E2E_TEST_ADMIN_TOKEN` as a masked/protected variable. It must match
`TEST_CLEANUP_TOKEN` in `/opt/brickback/.env`, and `TEST_CLEANUP_ENABLED=true`
must be set on the deployed host for the production smoke test to manage the
test account.

Optional production smoke variables:

```text
PROD_E2E_USERNAME_PREFIX=brickback-prod-e2e
PROD_E2E_PASSWORD=Password123
```

## GitLab Runner

The pipeline is written for GitLab runners that can run Docker-in-Docker. You do
not need GitLab Runner installed on the production host just for this deploy.

In the project, check **Settings > CI/CD > Runners** and make sure the project
has an available runner. If the build job fails with a Docker daemon or
privileged-mode error, enable a runner that supports Docker-in-Docker or switch
the build job to a self-hosted runner with Docker access.

## Required Host Tools

The Linux host needs:

```text
docker
docker compose
```

The deploy user needs permission to run Docker.

## Production Nginx

Production uses the GitLab-deployed Docker nginx service. The nginx container
reads `SERVER_NAME`, `TLS_CERTIFICATE`, and `TLS_CERTIFICATE_KEY` from
`/opt/brickback/.env`, then proxies to Spring Boot inside the Docker network.

```text
SERVER_NAME=example.com www.example.com
HTTP_PORT_BIND=80
HTTPS_PORT_BIND=443
TLS_CERTIFICATE=/etc/letsencrypt/live/example.com/fullchain.pem
TLS_CERTIFICATE_KEY=/etc/letsencrypt/live/example.com/privkey.pem
```

The production Compose file mounts `/etc/letsencrypt` from the host into the
nginx container as read-only, so existing Certbot certificates can be reused.
For the current `testomedi.com` server, set those values to the matching
`testomedi.com` certificate paths.

If a target server already runs system nginx on ports 80 and 443, disable it
before starting Docker nginx. The deploy script can do that automatically when
this is present in `/opt/brickback/.env`:

```text
STOP_HOST_NGINX=true
```

For that to work from GitLab, the `deploy` user needs passwordless permission
for the exact systemctl command. On AlmaLinux, create this sudoers file as root:

```sh
sudo visudo -f /etc/sudoers.d/brickback-deploy
```

With this content:

```text
deploy ALL=(root) NOPASSWD: /usr/bin/systemctl disable --now nginx
```

Then validate:

```sh
sudo -l -U deploy
```

Local development can keep using the repo-root `docker-compose.yml`, including
the nginx container and non-TLS local nginx template.

In production, Keycloak is also routed through Docker nginx on the same public
hostname. Set:

```text
KEYCLOAK_BROWSER_URL=https://example.com
```

Docker nginx proxies `/realms/`, `/resources/`, and `/admin/` to the Keycloak
container, and everything else to Spring Boot.

The root path `/` is intentionally served by Docker nginx as a public
"Site under construction" placeholder. It does not proxy to Spring Boot and does
not start the login flow. Protected application resources begin under `/walled`.

## Database Schema

Spring Boot uses Flyway migrations on startup. New hosts do not need manual SQL
for the access-control tables. The migration creates:

```text
profile
resource_profile
```

`profile.id` stores the local `users.id` and its access level.
`resource_profile.resource` stores the resource name and required level.

The current `AuthHelper` behavior is:

```text
missing profile row -> user level 0
missing resource_profile row -> resource level 0
resource level 0 -> any authenticated user can access
```

For a manual test setup:

```sql
insert into profile (id, level)
values (<LOCAL_USER_ID>, 3)
on conflict (id) do update set level = excluded.level;

insert into resource_profile (resource, level)
values ('test_path', 2), ('closed_path', 4)
on conflict (resource) do update set level = excluded.level;
```

Then `/walled/test_path` should pass for that user, while
`/walled/closed_path` should return 403.

## Email Setup

There are two separate email paths:

```text
Registration verification email -> Keycloak SMTP settings
Password reset email            -> Spring MAIL_* env variables
```

### Keycloak Verification Email

Deploy automatically syncs Keycloak SMTP from `/opt/brickback/.env` after
Keycloak starts. The same `MAIL_*` values used by Spring password-reset emails
are also used for Keycloak registration verification emails:

```text
MAIL_FROM=info@example.com
MAIL_USER=info@example.com
MAIL_PASSWORD=<mailbox-password>
MAIL_HOST=smtp.livemail.co.uk
MAIL_PORT=587
MAIL_STARTTLS_ENABLE=true
MAIL_SSL_ENABLE=false
```

You can also verify or change this in the Keycloak admin console:

```text
Realm: dev
Realm settings -> Email
```

For Fasthosts/Livemail:

```text
From: info@example.com
Host: smtp.livemail.co.uk
Port: 587
StartTLS: On
SSL: Off
Authentication: On
Username: info@example.com
Password: mailbox password
```

Click **Save**, then **Test connection**. Testing without saving only tests the
current form values; registration uses the saved realm settings.

### Spring Password Reset Email

Spring reads the `MAIL_*` variables from `/opt/brickback/.env`. After changing
them, recreate the Spring container:

```sh
cd /opt/brickback
docker compose --env-file .env --env-file .image.env -f docker-compose.prod.yml up -d --force-recreate springboot
```

If reset emails fail, check:

```sh
docker logs brickback-springboot-1 --since 10m | grep -i -A30 -B10 -E "mail|smtp|forgot|reset|ERROR|Exception|AuthenticationFailed|MailSendException|connect|timeout"
docker exec brickback-springboot-1 printenv | grep -E '^(MAIL_HOST|MAIL_PORT|MAIL_USER|MAIL_FROM|MAIL_STARTTLS_ENABLE|MAIL_SSL_ENABLE)='
docker exec brickback-springboot-1 sh -lc 'printf "MAIL_PASSWORD length=%s\n" "${#MAIL_PASSWORD}"'
```

## Test Account Cleanup

When `TEST_CLEANUP_ENABLED=true`, test users can be removed from both Keycloak
and the local database by email:

```sh
curl -k -X DELETE https://example.com/test-admin/users \
  -H "Content-Type: application/json" \
  -H "X-Test-Cleanup-Token: <TEST_CLEANUP_TOKEN>" \
  -d '{"email":"user@example.com"}'
```

Turn this off after testing:

```text
TEST_CLEANUP_ENABLED=false
```

The same guarded test-admin token is also used by the production smoke test to
mark the test account email verified and seed `/walled` access levels. Do not
enable it without a long random `TEST_CLEANUP_TOKEN`.

## Production Smoke Test

`ProdWalledSmokeE2ETest` runs against a deployed hostname such as
`https://testomedi.com`. It is intended to run first from a developer machine,
then later from GitLab CI.

The test:

```text
1. Deletes the configured test email through /test-admin/users.
2. Registers a fresh user through /register-form.
3. Marks the email verified through /test-admin/users/verify-email.
4. Seeds profile/resource_profile through /test-admin/walled-access.
5. Logs in through Keycloak.
6. Verifies /walled/test_path returns the authorized resource body.
7. Verifies /walled/closed_path returns 403.
8. Requests a password reset through /forgot-password.
9. Reads the reset token through /test-admin/password-reset-token.
10. Optionally verifies the reset email arrived in the real mailbox.
11. Resets the password and logs in with the new password.
12. Deletes the test user again.
```

By default the test uses guarded test-admin hooks instead of reading the real
mailbox. This proves the production registration/login/password-reset/walled
path without needing mailbox IMAP/API access in CI.

Required environment variables:

```text
RUN_PROD_E2E=true
PROD_E2E_BASE_URL=https://testomedi.com
PROD_E2E_EMAIL=<test-mailbox-or-test-address>
PROD_E2E_TEST_ADMIN_TOKEN=<TEST_CLEANUP_TOKEN from /opt/brickback/.env>
```

Optional:

```text
PROD_E2E_USERNAME_PREFIX=brickback-prod-e2e
PROD_E2E_PASSWORD=Password123
PROD_E2E_HEADLESS=false
PROD_E2E_VERIFY_RESET_EMAIL=false
```

For ad hoc real reset-email verification from a developer machine:

```text
PROD_E2E_VERIFY_RESET_EMAIL=true
PROD_E2E_MAIL_HOST=mail.livemail.co.uk
PROD_E2E_MAIL_PORT=993
PROD_E2E_MAIL_USER=info@testomedi.com
PROD_E2E_MAIL_PASSWORD=<mailbox-password>
```

If `PROD_E2E_MAIL_PASSWORD` is not set, the test falls back to `MAIL_PASSWORD`
from `.env`. CI should normally leave `PROD_E2E_VERIFY_RESET_EMAIL=false`.

Run from PowerShell:

```powershell
$env:RUN_PROD_E2E="true"
$env:PROD_E2E_BASE_URL="https://testomedi.com"
$env:PROD_E2E_EMAIL="info@testomedi.com"
$env:PROD_E2E_TEST_ADMIN_TOKEN="<token>"
$env:PROD_E2E_HEADLESS="false"
$env:PROD_E2E_VERIFY_RESET_EMAIL="false"
.\mvnw -q -Dtest=ProdWalledSmokeE2ETest test
```

The GitLab `prod_smoke_test` job runs automatically after `deploy_to_server`
on `main` and `master`. It sets:

```text
RUN_PROD_E2E=true
PROD_E2E_HEADLESS=true
PROD_E2E_VERIFY_RESET_EMAIL=false
```

Store `PROD_E2E_EMAIL` and `PROD_E2E_TEST_ADMIN_TOKEN` as CI variables.
Override `PROD_E2E_BASE_URL` in CI if the target is not the default
`https://testomedi.com`.

The CI job intentionally does not verify the real mailbox over IMAP. Keep
`PROD_E2E_VERIFY_RESET_EMAIL=false` in CI, and use the local PowerShell runner
for ad hoc mailbox delivery checks.

## Terraform Env File

Use `.env.example` as the shape for the Terraform-created `.env`. Do not commit
real secrets. The pipeline creates `.image.env` separately, so Terraform does
not need to know the application image tags.
