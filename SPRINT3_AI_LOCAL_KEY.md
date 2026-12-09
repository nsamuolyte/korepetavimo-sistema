# V8 private local key + START-FIX

This PRIVATE archive contains a live credential in `scripts/groq-key.local.ps1`. Do not distribute or publish this archive. The key is a local hardcoded default; `setup.cmd` automatically seeds `.env` when the key is missing or a placeholder. An existing non-placeholder key takes precedence, so rotation works. No DB credentials are modified by this change.

Run `setup.cmd starttest` or `setup.cmd startprod`. The START-FIX is included. No `setup.cmd key` is required. `setup.cmd aicheck` is optional.

The cumulative Git patch deliberately excludes the private key file. `.env` and the private key file are ignored. The key has been shared in chat and should be rotated before distribution. No real API call or Windows execution was performed for this update.
