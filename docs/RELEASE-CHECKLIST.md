# Release blockers and legal checklist

- Test build only: all content unlocked via BuildConfig.DEBUG; do not sell or publish as production.
- 14 units, 97 subunits, 723 unique syllabus nodes; 654 published HTML chapters and 69 pending, pinned to Academy commit b24c3c72ef7455f4487995468bfabe7f8442f4ef.
- Confirm publisher legal identity, verified support email/address and grievance contact; publish public privacy policy and functional external account deletion request route before Play release. Complete Data Safety and age audience disclosures; assess India DPDP phased requirements and consumer obligations with counsel.
- Deploy reviewed Firestore rules (Unit 14 support); not deployed by this repository commit. Server-side payment verification, one-time purchase and stable signing still pending. Offline progress persistence and full-content search require separate testing/implementation. Do not confuse a test unlock with verified paid entitlement.
- Raw bundled HTML can be extracted from an APK: production encryption/entitlement design not implemented in this change.
