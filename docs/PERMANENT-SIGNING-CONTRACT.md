# Mandatory permanent Android signing contract
Recorded 2026-12-05. Applies to all future Life Science Academy owner test, PayU and production APK updates. Read this file before creating a branch, editing build configuration or requesting a build. Carry this contract forward into future release branches; do not assume an unrelated branch has the signing setup.

## Fixed identity (public certificate metadata only)
- Application ID: com.aistudio.lifescienceacademy.kqvzbm
- Key alias: upload
- SHA-1: EA:13:0C:89:F2:DF:64:20:AA:A8:2F:83:AD:BF:FA:7A:EF:84:8A:BC
- SHA-256: 5F:3D:E6:E4:81:80:DD:0A:45:FC:71:BB:A0:2E:0C:A9:DA:DD:10:46:7B:FB:A1:2D:E6:D6:66:16:D4:06:34:90
- Firebase permanent-certificate configuration validated by pilot build 47414718831.
- Last verified owner APK: versionName 2.7-payu-test, versionCode 9. Build 47414718831, signing run 47493997118 attempt 3, job 145616812766. APK signature v2 and v3 passed; exact SHA-256 matched. User reported installation and Google login success. No successful end-to-end payment established.

## Private material
The existing key is held by the owner locally and in GitHub's protected spark-release environment. Use existing environment-scoped secrets SPARK_KEYSTORE_BASE64, SPARK_STORE_PASSWORD and SPARK_KEY_PASSWORD by reference only. Do not read, print, export, duplicate or commit secret values; do not request them through chat. Do not create a replacement keystore or delete existing Firebase fingerprints. Owner should maintain an independent encrypted off-device backup; its existence is not independently verified.

## Mandatory release gate
1. Preserve package ID, existing user data compatibility, and the canonical syllabus snapshot. Increment versionCode beyond the latest distributed compatible APK; check latest actual versions first.
2. Start from the verified signed-pilot or approved release baseline, not a temporary debug branch. Build non-debuggable unsigned APK without exposing the signing secrets; verify artifact identity and digest.
3. Use the separately reviewed signing job with environment spark-release and explicit owner approval. Both the release and authorized pilot branch policies must remain intact; do not bypass reviewers or broaden permissions. New branches need their own explicit authorization.
4. The workflow at .github/workflows/payu-owner-sign.yml is a verified reference for the exact 2.7 artifact, NOT a generic signer. It pins run ID 47414718831, artifact SHA-256 and versionCode 9. Update and review those inputs for each new build. Never rerun it to sign a different APK accidentally. The old random-debug workflow is not a substitute.
5. Verify the actual signed APK certificate against the exact permanent SHA-256 using apksigner verify --verbose --print-certs, verify versionCode and package, record the run, APK digest, and artifact expiry. Fail closed on a mismatch. Do not distribute unsigned or random-debug APKs as updates.
6. Keep test and live payment credentials and activation gates separate. Signing success is not payment readiness. No real checkout or public distribution without separate authorization and verified payment/entitlement tests.

GitHub artifacts in this public repository are not private distribution; they expire. Do not put secret material or customer data in them. Installed 2.7 with the same permanent certificate should accept a compatible higher-version update; device testing still required.
