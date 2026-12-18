## Latest owner decision — 2026-12-14 (supersedes prior Unit 1 guest access)

- Public guest access is limited to a dedicated DNA Replication sample-notes page with detailed teaching, original SVG diagrams, comparison tables and exam-style MCQs. It works without sign-in and remains outside the canonical curriculum manifest.
- All 14 syllabus units and every catalogue chapter are Premium-only. A signed-in account without active verified entitlement remains locked. Direct reader routes repeat the same check. The legacy Unit 1 manifest/Room free flag is metadata only and must not grant access.
- Keep Home/Syllabus/Search/Profile routes and study-first information architecture. Refresh the visual layer with light-first academic paper surfaces, teal accents, restrained glass-inspired floating navigation and top controls. Dense notes, figures and MCQs remain solid high-contrast surfaces. Preserve Botanical, Heritage, Royal, Maroon and optional Dark themes.
- Sample content lives under app/src/main/assets/sample-notes/, outside assets/notes/manifest.json and the 710-chapter bundler.
- Limitation: premium HTML remains bundled as readable APK assets. The in-app gate restricts normal app access but does not prevent APK asset extraction; stronger protection requires separate entitlement-keyed encryption/delivery.

# Life Science Academy — Project Master

**Owner-approved project direction and handover record. Last checkpoint: 2026-12-14 (IST).**
This file is the permanent project memory for future development sessions. It records decisions separately from implementation and verified outcomes. Always inspect the latest repository and build status before acting: a historical success does not prove the current release is working on a device. Never store credentials, private signing keys, service-account JSON, tokens, personal student data or private support details here.

## 1. Project identity and mission

- Android application: https://github.com/rahulthakurpatan/lifescienceacademyapp (production development branch: main).
- Authoritative curriculum and textbook source: https://github.com/rahulthakurpatan/lifescienceacademy (main).
- Existing website: https://rahulthakurpatan.github.io/lifescienceacademy/
- Audience: CSIR-UGC NET Life Sciences & Biotechnology and State SET Life Sciences aspirants.
- Mission: a high-quality, affordable, self-contained offline digital textbook library. Keep the established native Android design and Google authentication; no need to return to Google AI Studio for further code development.
- App package: `com.aistudio.lifescienceacademy.kqvzbm`; Kotlin namespace: `com.example`.
- Kotlin/Jetpack Compose UI, Room local catalog, local HTML WebView reader (not a website wrapper), Firebase Authentication/Firestore, Google Play Billing.

## 2. Owner-approved business model (current; supersedes earlier lifetime/monthly plans)

| Decision | Requirement |
|---|---|
| Free access | Dedicated DNA Replication sample notes page; no login required |
| Paid access | All 14 syllabus units and all catalogue chapters; login plus active verified entitlement required |
| Product | One upfront payment for 12 months, annual prepaid Google Play subscription |
| Product ID | `lsa_premium_annual` |
| Base plan ID | `annual-prepaid` |
| Automatic renewal | No; manual purchase/top-up through Play |
| India target consumer price | INR 299; actual price must come from Google Play Console |
| Revenue objective | Approximately INR 200 net per paid student per 12 months |
| Restore purchases | Original linked Firebase identity and Play account; no second charge for valid access |
| Superseded | INR 200 lifetime access; monthly and auto-renewing annual offers |

Illustrative pricing only: INR 299 / 1.18 × 0.85 ≈ INR 215.38 before additional applicable taxes, withholding or fee adjustments. Assumes tax-inclusive price, 18% GST and 15% Play fee on pre-tax value. Verify merchant tax treatment, eligibility, current Play fees and actual settlements; not a guarantee of net receipts. No live payment until configuration, security and end-to-end testing succeed.

## 3. Curriculum and offline content

Source of truth: Academy website `index.html`, curriculum node maps and approved published chapter HTML, not AI Studio sample syllabus. Current pinned snapshot: `515c0be24d5d93864aa45fec11b8e8eb1e13e7ff`.
Verified active manifest: 14 units, 96 subunits, 710 unique developed/published chapters, 0 pending nodes. Undeveloped nodes are excluded from the app catalog and active curriculum navigation; never fabricate teaching content or mark unfinished work as published.

| Unit | Title |
|---|---|
| 1 | Structure and Function of Biomolecules |
| 2 | Cellular Organization |
| 3 | Fundamental Processes |
| 4 | Cell Communication and Cell Signaling |
| 5 | Developmental Biology |
| 6 | System Physiology – Plant |
| 7 | System Physiology – Animal |
| 8 | Inheritance Biology |
| 9 | Evolution and Diversity of Life Forms |
| 10 | Ecology and Behavioural Biology |
| 11 | Bioinformatics and Computational Biology |
| 12 | Biochemical Engineering and Industrial Biotechnology |
| 13 | Advances in Biotechnology |
| 14 | Methods in Biology |

- `app/src/main/assets/notes/manifest.json`: mapped catalog. Canonical node ID e.g. 1.A.01; storage chapterId e.g. 1_A_01 for existing Firestore ID compatibility. Preserve identity/order across updates.
- `tools/bundle_academy.py`: copies exact linked published HTML from pinned Academy checkout at CI build time; requires 710 published nodes and rejects any pending or asset-less catalog entry; verifies counts, file existence, HTML and SHA-256; writes bundle audit.
- `BundledNotesHydrator` and Room schema v2 replace old catalog; chapter HTML loaded from packaged assets on demand rather than copying all into Room. Current search covers catalog metadata, not all chapter body text.
- No runtime website or syllabus sync required for offline reading. Retain this invariant. New content is delivered by a new APK/AAB update; update the manifest, source pin, validation counts and database catalog migration/version strategy together. Current build still depends on GitHub at build time.
- Preserve SVG, scientific tables, equations, questions and revision material. Test actual WebView rendering and interactive content; JavaScript is disabled by design in the offline reader, so website-specific JS behaviour is not automatically supported.
- Academy chapter creation belongs in the website repository and follows its own editorial/QA protocols. Do not silently rewrite or lower those standards.

## 4. Online versus offline architecture

Offline: syllabus, bundled published chapters, reader theme/font, metadata search, legal notices. Desired: durable local bookmarks and progress, later cloud reconciliation. Current cloud-dependent progress flows need offline persistence testing/improvement. Initial catalog loading also needs improvement (owner reported a refresh was necessary on the syllabus screen).
Online: first sign-in, Google Play checkout, server purchase verification/restore, Firebase profile/progress sync, account deletion and Play app updates. No runtime chapter hosting needed.
Security decision: server-verified premium expiry plus a maximum 30-day offline entitlement lease (then reverify online; never extend beyond purchase expiry). This is a proposed implementation policy chosen during development, subject to owner review. Refund/revocation may remain effective only after lease refresh. Do not claim full DRM or indefinite offline entitlement.

## 5. Firebase and billing implementation

Firebase project `gen-lang-client-0931013854`; named Firestore database `ai-studio-android-lifescie-0d2324f2-b312-4f96-8e28-d3cd0470cf1c`. Public identifiers only. Google configuration supplied via GitHub Actions secret `GOOGLE_SERVICES_JSON`; never print its contents.
- Billing code: `data/billing/PlayBillingManager.kt`, `AnnualEntitlement.kt`. Query annual prepaid product, reject recurring/wrong offers, bind Play purchase to UID hash, call HTTPS verifier, encrypted Keystore-backed entitlement cache; debug checkout disabled.
- Backend source: `functions/index.js`, `functions/entitlement.js`; validates Firebase identity and Google Play subscriptionsv2 response, annual prepaid product/base plan, ownership and Play expiry, acknowledges verified purchase and stores token ownership. Named Firestore collections `billingEntitlements` and `billingTokenOwners` are client-denied under repository rules. Backend must be deployed and tested before trusting it.
- Endpoint: `https://us-central1-gen-lang-client-0931013854.cloudfunctions.net/verifyAnnualAccess` (configured in client, not confirmed deployed).
- `PAYMENTS_ENABLED=true` only after safe configuration; use a separate test environment or documented test purchase setting for license testing. No real checkout in debug.
- Old client-written PRO values are not trusted. Repository rules remove client entitlement writes; **rules deployment has not been verified**.
- Release checklist: [annual payment deployment](docs/ANNUAL-PAYMENT-SETUP.md). Verify actual Play entitlement lifecycle, purchase acknowledgment, restore, refunds, expiry, replay, offline lease, reconnect and account deletion/retention. RTDN, operational monitoring and abuse prevention remain open.

## 6. Development history and latest verified state

| Change | Commit / evidence |
|---|---|
| Build workflow established, Firebase secret configuration, runner SDK workaround | `b74ac26a0b9ab00d0a26f5d005d4727672264473`; run 46447246140 successful |
| Authoritative mapping, offline bundle, debug unlock, five legal notices | `0e1e6709501cfb8171e3ee5cb17705b25ca4fa37`; run 46466959945 successful |
| Annual prepaid client/server code | `d65fa5810c205e264290ea346ac5cdde713ab957` |
| Existing named Firebase database and activation guard | `714192f0b2be5600a26f85b7164bc6e1dbc450ff` |
| Expired reader guard and safe debug plan preview | `f136dd8b477e60a0ad99f49ab3bd9da5f44ba134` |
| Latest verified build (2026-11-30) | [run 46476041423](https://github.com/rahulthakurpatan/lifescienceacademyapp/actions/runs/46476041423), successful; bundle audit, entitlement logic tests, compilation, APK signature verification and publishing succeeded |

Historical annual plan test APK: [download](https://github.com/rahulthakurpatan/lifescienceacademyapp/releases/download/test-46476041423-1/lifescienceacademy-test.apk), 73,471,237 bytes (~73.47 MB). This historical debug prerelease unlocked all units, no real checkout; superseded by Indian Scholar Edition. Not a production APK/AAB. Historical signing certificate (public fingerprints):
- SHA-1: 5F:E8:23:73:A4:5C:F3:C3:2D:FC:52:3D:28:AE:59:8A:7E:CB:64:85
- SHA-256: 75:29:9B:28:E8:60:7E:34:72:14:ED:93:41:FF:0C:F0:D1:B2:B1:52:22:FA:26:8F:7B:52:05:F7:83:D2:01:83

Owner confirmed installation, Google login (after fingerprint registration) and full syllabus display after refresh on **previous** mapping build 46466959945. Annual build device-testing status not confirmed. No end-to-end live payment or Play Store release confirmed. CI generates a different debug key on each run, so new test releases may need uninstall/reinstall and OAuth fingerprint registration. Avoid unnecessary APK builds until fixed.

## 7. Legal and publishing

Five in-app test notices: Privacy, Terms/Payments/Refunds, Exam Non-Affiliation, Copyright/Academic Integrity, Account/Data Deletion. Privacy and terms on login screen, all five in Profile. Drafts do not establish legal compliance.
Before commercial launch: confirm publisher identity, support email/address and grievance contact, public privacy policy and working external deletion request route (independent of any deleted GitHub Pages site), actual deletion/retention implementation incl. billing data, Play Data Safety and audience disclosures, review Indian consumer/privacy obligations and applicable DPDP commencement phases. Do not invent legal/contact details.

## 8. Prioritized pending work and launch gates

1. Permanent test signing key via protected secret or equivalent; separate protected production upload key and Play App Signing. Back up keys securely outside GitHub. Verify stable fingerprint and update installation without losing data.
2. Device-test latest APK, annual plan preview, all unit navigation, offline rendering, scientific figures, questions and initial catalog loading. Improve local durable progress/bookmarks and metadata/full-content search as required. Test low-memory and low-storage devices.
3. Complete/publish remaining 69 nodes (recheck latest website). Rebuild authoritative manifest and bundle, verify all approved nodes. Ensure upgrade path refreshes existing catalog without losing genuine progress.
4. Firebase/Play account setup: owner configures annual prepaid plan and price, billing/service-account permissions, backend deployment and Firestore rules. Confirm test product availability, expiry and restore. No payment before actual verified testing.
5. Protect premium content: raw bundled HTML is extractable today; encrypted entitlement cache is NOT chapter encryption. Design/test content protection, obfuscation and access controls. No 100% piracy protection promise.
6. Complete legal gates, release UI and accessibility, crash/performance checks, data deletion tests. Prepare signed production AAB, increment versionCode, internal/closed testing as applicable, Play Console review and release.
7. Secure source repositories: both currently public. Owner proposed exporting/backing up both and deleting after successful launch; preferred alternative is private repositories to preserve Git history and future updates. Final decision requires owner approval. First make verified complete backups (including git history), ensure CI can fetch private curriculum, establish independent public legal/support URLs, close public premium pages/remove old debug assets, review forks/cache exposure. Do not delete, privatize or change hosting without explicit approval and recovery plan.

## 9. Mandatory workflow for future assistants

- Read this file, the repo-specific `AGENTS.md` and relevant current code first. Inspect latest HEAD, manifest, actions/releases and open blockers. The repository is the project memory; chat summaries can be incomplete.
- Do actual repository work only when requested; explain only when user says not to act. Preserve existing app design, auth, curriculum and approved business decisions. No Google AI Studio dependency.
- Treat counts, prices, deployment, logs and payment status as facts only after verification. Separate source implementation, build verification, actual device tests and external deployment. Never call a queued build complete.
- Use atomic commits with expected branch head to preserve concurrent work. Avoid force pushes, destructive actions, secret disclosure and unsolicited infrastructure changes.
- Update this master file with each material decision, build/release result, device test and blocker. Use dated evidence and mark superseded decisions. Keep it concise enough for handover; link to detailed docs.
- Documentation-only changes should not trigger Android build. Do not regenerate signing keys unnecessarily.
- User prefers Hindi/Hinglish communication, practical testing and concrete completion reports. Final report should name changed files/commit, actual verification, outstanding actions and limitations.

## 10. Resume prompt for any future chat

"Continue Life Science Academy Android development. Read PROJECT-MASTER.md and AGENTS.md in rahulthakurpatan/lifescienceacademyapp, verify latest main and releases, then continue my requested task without changing the approved offline annual-prepaid model. Report actual work, verification and remaining blockers."


## 11. Indian Scholar Edition (owner approved 2026-12-01)

Guest-first app, complete catalog exploration without authentication, Unit 1 open, Units 2–14 locked until verified entitlement (including test builds). No debug all-unit override. Optional Google login from Profile/plan; purchase/restore require sign-in. No automatic sign-in popup on launch. Target branding Life Science Academy – CSIR NET and All State SETs; package unchanged. Home theme selector (Botanical default, Heritage, Royal, Maroon, Dark), Track Your Progress card, local exam/goal preferences and independent device Room database for bookmarks, mastery, reading position and approximate foreground study time. Device learning records shared across guest/sign-in on same installation; old Firestore progress retained in cloud, not automatically imported. Clear local records explicitly from Profile. Public support information supplied by owner is displayed in Profile and test privacy notice. Annual plan benefits expanded; ₹299 target and no auto-renewal unchanged. 69 pending nodes remain for later textbook development/wrapping; current 654 published chapters and source pin preserved. This section supersedes older mandatory-login and debug-unlock descriptions. Code/build/device verification must be recorded separately. No actual checkout or production launch before account reinstatement and required external setup.

### Verified Indian Scholar APK — 2026-12-01
- Source commit: `e56f860fa561897035d6dc1c7edb29317ae0040f`. Build [46589965474](https://github.com/rahulthakurpatan/lifescienceacademyapp/actions/runs/46589965474) completed successfully. Exact source bundle audit: 723 nodes, 654 published, 69 pending, 134,258,262 bytes. Annual entitlement tests, Android debug compilation, APK signature verification, artifact upload and prerelease publication succeeded. New Room instrumentation test is included but has not been executed on a device/emulator.
- [Latest test APK](https://github.com/rahulthakurpatan/lifescienceacademyapp/releases/download/test-46589965474-1/lifescienceacademy-test.apk), 73,520,857 bytes. Version 2.0-test, same package, versionCode 2. Guest-first, Unit 1 free, Units 2–14 locked; real checkout disabled.
- SHA-1: 1A:A2:8D:D0:63:CE:10:0F:7E:AB:4B:52:FC:AC:56:1B:B8:17:0D:A9
- SHA-256: AB:A4:DA:84:A4:64:B3:3B:42:C8:ED:95:D1:73:70:A8:48:7A:14:5C:88:A6:03:CD:D4:14:87:E4:2A:95:BE:6E
- Debug key still changes per build; register both new fingerprints before optional Google login. Old signature prevents in-place installation; uninstalling/clearing data may erase device-local learning records. Permanent signing key remains open. Owner's actual device verification of guest/offline reading, themes, progress, lock and support is pending. Payment/Play production remains blocked until external setup, testing and account issue resolved.

## 12. Manual UPI pilot (owner direction 2026-12-03)
Owner supplied a business UPI address, WhatsApp contact and Google admin email for a manual INR 299 annual membership pilot outside Google Play. Keep actual settings out of the public repository. Stage 1 adds server order/report/review, duplicate-reference protection and common entitlement recognition; checkout remains off by default. Admin identity requires verified configured email plus a privileged custom claim. Android checkout UX, admin dashboard, deployment, KYC/store/provider approval, security tests and actual payment verification are not complete. See [manual UPI setup](docs/MANUAL-UPI-SETUP.md). The previous Play Billing source is retained. No production release or payment activation authorized by this commit.

### Spark pilot security setup — stage 1 candidate
Owner confirmed Spark and reported creating an administrator allowlist record in Firestore. The live rules supplied by owner are older than the repository rules: unit progress stops at 13, and clients may set subscription fields. Prepared [read-only Spark stage 1 rules candidate](docs/firestore-spark-stage1.rules) and [validation notes](docs/SPARK-RULES-STAGE1.md), preserving current profile/progress rules and closing legacy subscription writes. Admin allowlist mutations and payment/membership writes remain blocked for all clients. Owner identifiers not committed. Candidate not deployed, parser/emulator validation pending; canonical firestore.rules remains unchanged until review. Future Spark-specific entitlement/admin workflow is not implemented.

### Spark pilot isolated development branch — 2026-12-03
Owner reports stage 1 rules published and requests preserving existing setup/revert. Isolated branch adds gated native UPI and WhatsApp UI, native admin approval dashboard, atomic Firestore stage 2 candidate, separate online-verified offline lease, default-off build flag, rollback notes. No live config/rules change, no production release. See [Spark pilot](docs/SPARK-PILOT.md). Compile and authorization/device QA pending. Existing Play code and main preserved. Separate web admin and cross-channel migration pending.

### Spark 2.2 Premium benefits and production gate — 2026-12-03
Prior pilot CI build 47078984223 and emulator authorization tests 47078984492 succeeded; device sign-in issue after uninstall reported, resolution unconfirmed. Restored complete benefits in Spark sheet with truthful current content counts, manual payment and offline limitations; WhatsApp now optional after report. Version 2.2 pilot code 4; default Play source unchanged, main unchanged. Owner-directed production readiness guide: [PRODUCTION-GATE.md](docs/PRODUCTION-GATE.md). New build and device QA pending. Owner must create/retain durable signing key; no paid launch, live rules change, or credential handling authorized by this change.

### Isolated signed release candidate — 2026-12-03
# Owner-approved signing candidate workflow
Release branch release/spark-production is isolated from main and development. Previous CI: 47087497185 and 47087497279 both success. Owner generated permanent JKS locally and reports registering fingerprints, local backup hash match, GitHub CLI ADMIN access, environment settings saved. Environment API access from connector unavailable: verify exact persisted policy and reviewer using owner CLI before adding secrets. Off-device encrypted backup still unconfirmed.

Workflow .github/workflows/spark-signed-candidate.yml runs only on push changing release/BUILD_REQUEST on exact release branch. No such trigger added yet. Build job gets only dedicated Firebase config repo secret SPARK_GOOGLE_SERVICES_JSON. Separate signing job requires spark-release environment and reviewer approval; no source checkout or Gradle execution with key. Environment must restrict exact branch and prevent bypass; owner self-approval deliberately permitted, not independent two-person review. Signing job checks actual certificate SHA256, removes temp key; no release creation, upload artifact only. Public repository means artifacts are accessible to signed-in users with read access, not private distribution. Candidate has real UPI creation/report/admin mutation disabled at build time. Still requires device QA, correct named DB, and legal/store checks. Signing secrets must be environment-scoped only; never put key or passwords in repository files/repository-wide secrets. Review exact run commit and workflow before approving; do not approve unexpected runs. Protect GitHub account with 2FA. GitHub runner exposure remains a risk; local signing remains fallback. Do not upload secrets until policy verified and encrypted backup stored separately.

### First permanent signing candidate request — 2026-12-03
Owner screenshots confirm successful CLI writes for dedicated Firebase config and all three spark-release environment signing secrets; secret values were not inspected. Owner reports off-device encrypted Drive backup; local decrypt/hash matched. Owner CLI screenshot confirms exact release branch and required reviewer; owner reports can_admins_bypass=false. Request first 2.3 signed candidate build via release/BUILD_REQUEST. Review signing job before approving; actual key/password correctness, Firebase JSON and signature still require CI verification. No public release, Firebase deployment or payment activation. Artifact in public repo is accessible to signed-in read users; candidate checkout and admin mutations are disabled. Main and development unchanged.

### 2.4 controlled UPI pilot and full benefits — 2026-12-03
2.3 signed candidate CI run 47118475474 succeeded including exact owner certificate SHA256 check; signed artifact 15730917016. Owner reports incomplete benefits display; source had 15 rows in modal bottom sheet. Replace with full-screen scrollable benefits/payment tabs, split benefit categories, live catalog counts, explicit payment confirmation and pilot-only checkout. 2.4 versionCode 6; same package/key. Stage3 adds owner-managed verified-email invitation; default deny, existing reporting remains possible after switch-off. Emulator authorization tests gate signing, compile gated. Pilot-capable build only, no production Firestore/merchant config changes. Legal notices revised as drafts; provider acceptance, final legal, device QA, separate learner invitation and real credit test pending. Main unchanged. See docs/SPARK-PILOT-ACTIVATION.md. No claims of device display verification or paid launch.

### 2.5 first-listing preparation — 2026-12-03
2.4 run 47124238313 passed compilation, emulator and signature; artifact 15731004732. Owner reports version checked and requests first listing before 10 Dec and ₹299 black/green. Added reusable price chip and black/green pay CTA, home/profile/payment/admin price treatment; corrected home Play-only copy for Spark. Stage4 publicCheckout switch is opt-in, false/absent defaults pilot-only, enabled still required. Rules tests extended; versionCode 7, same signing key and package. No live deployment, config update, public payment or listing done. See docs/RELEASE-10DEC.md for gated rollout. Device results, actual bank credit and merchant/store acceptance still pending. Main preserved.

### PAUSED — verified 2.5 candidate and device pilot checkpoint — 2026-12-03 IST
Owner explicitly requested preservation and pause after reporting a merchant-account issue; same payer/merchant account is suspected by owner, not diagnosed. Resume here rather than rebuilding or repeating setup. Current active release path is isolated release/spark-production, Spark manual UPI annual INR 299 (12 months, no automatic renewal); historical Play/Blaze directions above are not the active checkout path. No production release authorized.

- Signed candidate source `1d6d4f16dbcf49c47f3da7cf334d2f22859611e1`, version 2.5-spark-release, versionCode 7. [CI run 47127967765](https://github.com/rahulthakurpatan/lifescienceacademyapp/actions/runs/47127967765) succeeded (Android build, stage 4 rules emulator: 10 passed, exact permanent certificate SHA256 verification). [Signed artifact 15738584250](https://github.com/rahulthakurpatan/lifescienceacademyapp/actions/runs/47127967765/artifacts/15738584250), spark-signed-candidate ZIP 57,326,581 bytes, temporary retention 7 days. Preserve installed APK/local signed copy securely; CI artifact is not a permanent archive. Same package and key; owner reports in-place update over old APK succeeded and Google sign-in remained saved. Do not uninstall or clear data. Owner reports encrypted off-device key backup; no key/secret values stored here.
- Owner reports Stage 4 rules published to existing named DB; production rules not independently inspected. Device screenshots showed admin dashboard visible for admin, merchant configuration read, and checkout disabled with switches off. Load-orders result and full server authorization not independently verified. Separate student sign-in succeeded; invitation warning disappeared after adding first pilot allowlist record and admin dashboard was absent. Second student pilot record also reported saved. No student identity/merchant values stored here.
- Checkout button initially remained disabled on both pilot accounts even after enabled=true. Firebase screenshot showed only enabled, publicCheckout, upi and payee; missing required whatsapp string explained the failure (SparkConfig.valid requires VPA regex, whatsapp matching 91 followed by 10 digits, nonblank payee). Owner added field and confirmed payment option appeared. No APK/rules change necessary. All five fields are required for this build. No actual credit, order submission, approval or premium entitlement verified. Merchant problem unspecified; same-account payer/payee is a hypothesis only, not a confirmed reason. Do not assume failure or retry a possibly debited payment; reconcile bank/provider status first.
- Safe pause: owner instructed to set lsaPaymentConfig/current.enabled=false and keep publicCheckout=false (both boolean). Actual switch-off NOT confirmed; check console on resume. Preserve rules, pilot/admin records, config, any existing orders and references; do not delete or recreate. No direct Firebase access or live changes by assistant. Owner should retain existing signed APK and encrypted key backup privately.
- Resume gates: confirm switches and any prior order/debit status; verify merchant eligibility, actual VPA and receiving account, and use a distinct consenting payer account where appropriate. Keep publicCheckout=false; limit enabled pilot accounts to necessary tester(s), enable only for controlled test. Check correct recipient/INR 299 in UPI app; never collect PIN/OTP; independently verify bank credit and unique 12-digit reference; submit report, admin verify/activate, student restore, verify locked units unlock, 12-month expiry and offline lease, then disable new payments. Test non-invited denial, duplicate reference, refund/revoke and deletion as appropriate before commercial rollout. Do not bypass Play account termination. Provider/store acceptance, legal/public privacy/refund/deletion pages, final content refresh, QA and listing remain pending. First listing target before Dec 10 is not guaranteed.
- Docs-only checkpoint: no app source, build trigger, main, Firebase settings or public release changes. Resume from installed 2.5 rather than generating a new APK unless a verified defect requires it.

### 2.6 Contact for Full Access — owner approved 2026-12-04
Owner chooses enquiry-only first listing before PayU live activation. Existing 2.5 direct UPI tests hit risk/abort alerts; owner reports merchant QR scan worked, not confirmed credit. PayU test merchant key/salt available per owner; no credentials received or committed. App-store URL may support live onboarding but acceptance must be confirmed by PayU. Preserve 2.5 historical signed candidate and all payment code; no QR integration now. 2.6 versionCode 8, same package/key, native full benefits and WhatsApp generic enquiry using already public support contact. No new order/report/admin mutations or direct UPI payment: compile flag hard false independent of Firestore; existing verified entitlements can restore. Contact works for guest, no personal account data in draft, explicit send by user. Price is planned INR 299 annual; no payment solicitation or activation via WhatsApp. Updated home/profile/legal copy to reflect actual behavior. Keep both Firebase switches false and reconcile any legacy orders separately; assistant has not changed live settings. Pinned content remains 654/723, no claim all chapters published. First listing requires CI/signature, owner device QA, accurate listing, privacy/deletion/support pages, provider/store review. No live checkout, store upload or PayU production integration yet. Main unchanged. Future PayU test backend must separate sandbox grants from production and protect secrets; never ship salt in APK.\n
### AAB listing candidate — 2026-12-04
Owner reports APK upload unsuccessful (error not supplied) and requests AAB. Extend protected workflow to build unsigned APK and AAB from same 2.6 contact source, then sign APK with apksigner and AAB with jarsigner, verify exact permanent certificate and archive integrity. No change to app versionCode 8, package, source content, Firebase or checkout. Owner approval required; bundle build/signing/store acceptance not yet verified. Store-generated APK signing certificate must be checked before distribution because different signing would affect updates and Google sign-in. Main preserved.


### 2026-12-08 — Owner-authorized direct-download preview 4.1
- Published the exact previously signed non-debuggable APK (versionCode 16; 709/723 packaged chapters) from signing run 47791356618, artifact 16046957147, without rebuilding or re-signing. Publication workflow 48034965035 succeeded on isolated branch release/direct-download-4.1. Public prerelease v4.1-direct-preview asset LSA-4.1-Signed.apk: 61,226,209 bytes; SHA-256 54a29da6d19a4185aa03a982923059c18a6483a9da3639038fe7af102d56964d; release asset digest matches original signing log. Permanent certificate unchanged.
- Direct download: https://github.com/rahulthakurpatan/lifescienceacademyapp/releases/download/v4.1-direct-preview/LSA-4.1-Signed.apk . Distribution site rahulthakurpatan/lifescienceacademyhost main commit ee5dfd14ed0a9d01bd6f548bb241f247acb8f00c connects navigation, hero and release download controls to this exact asset; main tree and link count verified. Pages run 48035067928 in progress at checkpoint. Live browser download and device/payment acceptance not independently verified. Public preview, not certification of production readiness. No change to application source, key, payment settings, Firebase rules or current development branch. Android security protections remain enabled.


## 13. V4.5.1 native testimonials onboarding — owner approved 2026-12-17

- New isolated feature branch: `feature/v4.5.1-native-testimonials`, created from `release/v4.5-production`. The V4.5 base branch remains unchanged.
- Scope is limited to a native Jetpack Compose testimonials introduction immediately after the existing local intro video: three horizontally swipeable pages, ten supplied student names/categories distributed 4 + 3 + 3, centrally aligned cards, existing bundled Academy app mark, light background, page dots and final-page Continue to App.
- Local DataStore marks the intro as complete and queues testimonials atomically. Continue marks testimonials complete. Existing installations with the intro already seen and no testimonials flag default to bypassing the new screen, so an app update does not unexpectedly replay onboarding. No Firebase/API/backend or new dependency.
- Student roster and exam labels: Aman Chadar (CSIR NET Aspirant), Madhuri Gupta (MP SET Aspirant), Swaji Joshi (UP SET Aspirant), Kapil Verma (CSIR NET Aspirant), Sneha Pandey (CSIR NET Aspirant), Reena Thakur (Kerala SET Aspirant), Sourabh Singh Thakur (MP SET Aspirant), Siddhi Thakur (CSIR NET Aspirant), Aparna Mishra (CG SET Aspirant), Deepak Chandel (AP SET Aspirant).
- Owner supplied names/categories only, not actual review text or confirmed star ratings. Current cards deliberately show outlined star placeholders and a neutral pending-feedback message. Do not invent quotes, claims or ratings; replace placeholders only after the students' actual feedback and publication permission are obtained.
- Changed source files: `ui/screens/TestimonialsScreen.kt` (new), `MainActivity.kt`, `data/local/UserPreferencesRepository.kt`. Implementation note: `docs/V4.5.1-TESTIMONIALS-IMPLEMENTATION.md`.
- PayU redirect, Firebase authentication/data/functions, OneSignal, reminders, syllabus/catalog, package ID and release signing configuration were not intentionally changed. CI/Gradle, emulator and physical-device verification remain pending until results are available.

## 12. V4.5.1 UI integration checkpoint — 2026-12-18

- Working branch: `feature/v4.5.1-native-testimonials`; production branch `release/v4.5-production` was not changed.
- Native onboarding now uses five horizontally swipeable pages with three vertical cards per page (15 slots). Ten supplied student names are used once each; five unnamed slots remain explicitly pending. No fabricated review text or star ratings. Existing intro/DataStore routing remains local and avoids replaying the new testimonials page for installs whose intro was already marked seen.
- Shared unit artwork mapping now renders the 14 unit-specific WebP resources on both Home Dashboard unit tiles and Syllabus Explorer cards. Each card also shows a short unit description while preserving existing progress, lock, navigation and paywall callbacks.
- Coil animated-WebP decoder support added for Android 9+; fallback remains static on older Android versions. The currently uploaded 14 files are 640×360 **static** WebP (not animated) and total 18,908,424 bytes (~18.9 MB). Replace with genuinely animated, optimized WebP assets when supplied.
- Legacy Unit 7 and Unit 9 GIFs were moved intact to `docs/thumbnail-backups/` to preserve originals without Android resource-name collision or APK packaging.
- Test workflow now stamps debug candidate APK as `4.5.1-test`, versionCode 20. Backend, Firebase, authentication, entitlement, curriculum bundle, OneSignal, notification scheduling, payment code and signing configuration were not changed.
- Latest source commit at this checkpoint: `6805a036aebbb390928bdcf62a4778496ebc9f9d`. GitHub Actions test build run 73: https://github.com/rahulthakurpatan/lifescienceacademyapp/actions/runs/50302582226 . At documentation time, Firebase setup, Android SDK install, test signing-key generation, 710-node curriculum bundling and all 9 annual entitlement tests had passed; Gradle APK compilation was still running. APK signature/artifact/device tests remain unverified until run completion.
- No production merge, Play release, live payment test, Firebase deployment or device test is claimed.


## 14. V4.5.1 testimonial and default-theme corrections — 2026-12-18

Owner requested only three presentation corrections on `feature/v4.5.1-native-testimonials`; keep `release/v4.5-production` untouched.

- First-install/default theme: `ReaderPreferences.themeMode` and `ThemeMode.fromStored()` now fall back to `HIGH_CONTRAST_DARK`. Existing persisted user theme choices remain respected; theme switching is unchanged.
- Testimonials: preserve the existing Academy logo asset on every swipe page and the 5-page horizontal pager. Replace pending placeholders with the ten owner-supplied 5-star student reviews, professionally edited without adding unsupported outcomes. Two real testimonials per page. Names/categories as supplied, including “Deepak” (no invented surname).
- Files: `app/src/main/java/com/example/data/local/UserPreferencesRepository.kt`, `app/src/main/java/com/example/ui/theme/Theme.kt`, `app/src/main/java/com/example/ui/screens/TestimonialsScreen.kt`.
- Source commits: `b7e4f3d` (preferences default), `cf85d00` (stored-theme fallback), `96aa3cd` (ten testimonials).
- Automated test APK workflow run: [50329625058](https://github.com/rahulthakurpatan/lifescienceacademyapp/actions/runs/50329625058), initially queued and subsequently in progress. Record final build result and artifact after completion.
- This is the Android test-APK workflow (debug signing, version 4.5.1-test/code 20), not the permanent owner-signed production artifact. Do not present it as production-signed. The permanent-sign workflow currently references a separate fixed production-candidate run/artifact and must not be pointed at this debug APK.
