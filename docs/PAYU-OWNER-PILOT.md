# Owner-only PayU sandbox pilot
Base: permanent-signed contact candidate 2.6 (versionCode 8), commit fc7f76cad5bc6ebe257d82562ade965f76d06902.
Pilot: 2.7-payu-test (versionCode 9), unchanged application ID, non-debuggable, PayU SDK test mode only.
The workflow builds an UNSIGNED artifact. It does not publish an APK release or consume the production signing key. The owner must sign locally using the original Termux upload keystore (alias upload) and verify the SHA-256 certificate matches 5f3de6e48180dd0a45fc71bba02e0ca9dadd10467bfba12de6d66616d4063490. Do not create a new key or upload the private key or passwords.
Do not install the artifact until signature, version, app database compatibility, backend deployment and sandbox verification have been checked. A device with the older randomly signed debug APK will still need the original matching key or a separately backed-up migration. Production release branch and real payment switch remain unchanged.
