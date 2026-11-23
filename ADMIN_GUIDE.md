# Admin guide

Set `TANDEM_ADMIN_EMAIL` and `TANDEM_ADMIN_PASSWORD` before first startup. Initialization creates the account only if the email does not exist and never resets an existing password. Use a secret manager for deployed credentials.

Open `/admin` to generate registration codes (1–20 uses, seven-day expiry), review accounts, and inspect the latest 100 audit records. Task removal is soft deletion and logs an audit event with a reason.

Account activation/deactivation, task cleanup/restoration, invitation management, and audit history are present. Broader goal/challenge/journal recovery, category management, score settings, and full audit value comparison remain limited.
