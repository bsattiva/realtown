# Brickback

Brickback is deployed with GitLab CI to a Linux host running Docker Compose.

For production setup, new-machine requirements, environment variables, nginx,
database migrations, Keycloak SMTP, Spring password-reset SMTP, and test account
cleanup, see:

[deploy/README.md](deploy/README.md)

## Email Summary

There are two email configurations:

```text
Registration verification email -> Keycloak realm dev SMTP settings
Password reset email            -> Spring MAIL_* variables in /opt/brickback/.env
```

For Fasthosts/Livemail, both usually use:

```text
SMTP host: smtp.livemail.co.uk
Port: 587
StartTLS: enabled
SSL: disabled
Username: full mailbox address, for example info@testomedi.com
Password: mailbox password
```

Use the mailbox password, not the Fasthosts control-panel password, Keycloak
admin password, or application admin password.
