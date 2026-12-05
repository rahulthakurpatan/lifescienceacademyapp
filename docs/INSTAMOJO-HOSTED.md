# Instamojo hosted checkout — 2026-12-05
Owner requested the simplest integration without a native SDK. Dedicated branch from signed 2.8, commit 11bf7529e0f269297053f82227a7085ab7d73613; package and permanent signing contract unchanged. 709 bundled HTML chapters of 723, versionCode 10 baseline; next APK must use a higher version and a separately approved signing workflow. No new APK or cloud deployment yet.
## Credentials
Existing Private API Key, Private Auth Token, Private Salt belong to the V1.1 integration. Owner must confirm sandbox versus live. Sandbox dashboard https://test.instamojo.com/integrations/; live dashboard https://www.instamojo.com/integrations/. Never paste values in chat, repository, APK or logs. Future separate backend secrets INSTAMOJO_API_KEY, INSTAMOJO_AUTH_TOKEN, INSTAMOJO_SALT. Do not overwrite PayU secrets. Separate sandbox backend and test-only entitlement store; no live switch enabled. Do not deploy until authorized and permitted.
## Contract stage
Pure request and verification primitives only; no routes, transport calls, Firebase writes or Android checkout integration. Uses fixed INR 299, no repeated payments, order UUID in purpose, HTTPS return/webhook, sandbox origin only, HMAC-SHA1 validation per provider documentation, strict provider request/payment/amount/currency/status matching. No production grant. Synthetic fixture tests are not provider interoperability evidence. Actual sandbox response schema (including payment ID and currency fields) requires validation; reject missing fields rather than invent values.
## Next gate
1. Confirm credential mode and API eligibility.
2. Build a separately authorized backend with Firebase ID-token verification and verified email, durable UID-bound orders, idempotent checkout and request/payment ownership constraints, rate limits, protected secrets, exact provider API status retrieval, transactionally unique test entitlements, expiry and restore; no real payments enabled.
3. App opens only provider-verified HTTPS URL in system browser, authenticated verify/restore after return; no credentials or redirect-trusted access. Keep guest Unit 1 free and offline syllabus unchanged. Test cancel, duplicate callbacks, wrong amount/UID, expiry, replay and refunds/revocation. Validate real sandbox payloads before APK signing.
4. Separate production review, verified merchant onboarding, legal notices, owner approval and commercial activation. Do not distribute an unsigned or randomly signed APK.
## References
https://docs.instamojo.com/v1.1/reference/create-a-request
https://docs.instamojo.com/v1.1/reference/get-details-of-payment
https://docs.instamojo.com/reference/payments-api
https://docs.instamojo.com/v1.1/reference/what-is-the-difference-between-the-sandbox-and-production-environment
