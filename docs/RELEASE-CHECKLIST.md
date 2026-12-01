# Release blockers and legal checklist

See [PROJECT-MASTER.md](../PROJECT-MASTER.md) for authoritative decisions, dated evidence and current priorities. See [annual payment setup](ANNUAL-PAYMENT-SETUP.md) for billing configuration.
- Debug test build only: Unit 1 free, premium locked; real checkout disabled. Do not sell or publish as production.
- Snapshot b24c3c72ef7455f4487995468bfabe7f8442f4ef: 14 units, 97 subunits, 723 unique nodes; 654 published, 69 pending. Refresh and verify complete content before production.
- Annual prepaid billing replaces lifetime/monthly/auto-renewal plans. INR 299 target India price, 12 months, no auto-renewal. Client and backend source committed, CI tests and latest debug build succeeded. External Play product setup, backend/rules deployment and end-to-end testing remain unverified.
- Confirm publisher identity, verified support email/address and grievance contact; public privacy policy, functional external account/data deletion route, billing-record retention/deletion, Data Safety and audience disclosures; review applicable India legal requirements.
- Stable test/production signing, device-test new local progress, full-content search, premium chapter protection and device QA remain open. Raw HTML is extractable; encrypted entitlement cache does not encrypt chapters.
- Confirm secure backup/restore and private-repo CI before any repository visibility or website changes.
