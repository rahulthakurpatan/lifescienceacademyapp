# Owner-only PayU sandbox pilot
Base: permanent-signed contact candidate 2.6 (versionCode 8), commit fc7f76cad5bc6ebe257d82562ade965f76d06902.
Pilot: 2.7-payu-test (versionCode 9), unchanged application ID, non-debuggable, PayU SDK test mode only.

**Mandatory for all future builds:** [Permanent signing contract](PERMANENT-SIGNING-CONTRACT.md).
The build workflow produces an unsigned artifact; a separate owner-approved signing workflow uses the existing protected spark-release environment. Signing run 47493997118 attempt 3 succeeded and the original permanent certificate matched. No new key is necessary. Local signing is a fallback only; never transmit the private key or passwords. No public release is created.
User reported installation and Google login success, but payment failed. Backend deployment and verified entitlement testing remain incomplete. Production release branch and real payment switch remain unchanged.
