# Production release gate — external UPI edition (2026-12-03)

Owner requested complete Premium benefits and production readiness, preserving existing main and rollback. This branch is not authorized for public paid launch. No Firebase production changes or secret creation in this change.

## Current evidence
- Main baseline fb2297bda9a0951421d72762b707fb091b735323 remains the rollback point.
- Prior pilot commit 8c818513d785ba9db272b0190a2b68b361ba50ef: Android debug CI run 47078984223 succeeded, APK signature and artifact verified; Firestore emulator run 47078984492 succeeded. Device login had a reported problem after uninstall; owner has not confirmed resolution.
- Pilot 2.2 restores all prior benefit categories before login and adds clear manual-payment, renewal, offline recheck and content-update limitations. Prior Play sheet unchanged. WhatsApp is now explicitly user-initiated after reporting; optional. No new chapters bundled in this change. Existing source pin remains 654 published of 723; 69 pending. New build/QA pending.

## Gate 1 — owner-controlled signing
Create a durable app signing keystore on a trusted local computer. Use JDK keytool, with no password in command arguments:
    keytool -genkeypair -v -keystore lsa-release.jks -storetype JKS -alias upload -keyalg RSA -keysize 2048 -validity 10000
    keytool -list -v -keystore lsa-release.jks -alias upload
Only do this if no earlier production signing key exists. The name upload is the alias expected by the current Gradle release configuration; for external distribution this is the actual app signing key. Store the JKS and passwords securely, with separate encrypted backups. Never commit to Git or send key/password over chat. Register public SHA-1 and SHA-256 in the existing Firebase Android app; download refreshed google-services.json and replace the current secure CI config or local app config. Never remove old fingerprints until migration is complete. Existing debug APK cannot be updated in place by a different release certificate; preserve device-local records first. For future updates use the same key and monotonically increasing versionCode.

A local non-debug signed build uses the existing release signing configuration, owner-supplied KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD, alias upload, and gradle :app:assembleRelease -PsparkManualUpi=true. The local source must first bundle the canonical Academy snapshot using tools/bundle_academy.py; ensure actual content counts and config before signing. A dedicated gated production CI workflow is not yet prepared; do not share signing credentials with an unreviewed runner.

## Gate 2 — product and compliance
Verify PhonePe Appstore acceptance of manual business UPI and applicable distribution requirements; merchant UPI provider permits this use; business identity, support and refund/receipt process. Existing Play publisher account termination is unresolved; no Play distribution or alternative-account evasion. Update privacy, terms, refund, account deletion and data retention for manual payment (WhatsApp shares email/ref only with consent); review obligations for paid digital content in India. Resolve old payment record deletion/retention and historical audit workflow. Validate current website curriculum and bundle a verified launch snapshot. No promise of all 723 published until verified.

## Gate 3 — staging
Keep config.enabled false. Use a separate test Firebase project or emulator with fake users/refs for destructive tests. Stage 2 rules tested in emulator on prior commit, must review and re-run on new commit. Verify correct named database, free quota, and actual deployed stage 1 backup; use a reviewed diff and rollback. Test owner and non-admin accounts, cross-user access, duplicate reference, approval/reject/revoke, expiry, logout, restore, offline after reboot, and local data preservation. Review offline lease limitations and actual bundled HTML extraction risks. Verify admin access and limits (100 current orders, no full history UI yet). Do not approve real payment based on screenshot alone.

## Gate 4 — controlled real-money pilot
Only after all applicable gates: owner authorization for final rules and merchant configuration. Release-mode signed APK distributed privately to consenting pilot account, with controlled checkout allowlisting or isolated environment; no public rollout. Verify correct destination and amount, actual ₹299 bank credit, unique reference, receipt and refund process, verified grant 12 months and expiry. Verify restore and revocation. If failing, disable new checkout and keep records. Debug preview cannot charge.

## Gate 5 — public launch
Publish only after signoff and store/provider approval, stable key, verified release artifact, and completed legal/support process. Retain source baseline, deployment backup, signed version rollback plan; do not reset or force push. Main remains unchanged until approved merge. Never erase payment ledgers during rollback.
