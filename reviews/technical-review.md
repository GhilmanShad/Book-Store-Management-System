# Technical inspection • 5 December 2026
The assistant inspected the prior source while preparing 0.2.0. Student self-review and independent peer review remain pending.
| Finding | Resolution | Evidence |
| --- | --- | --- |
| The owner bootstrap and employee creation repeated the password policy. | Extracted Rules.validPassword and retained both callers. | Seven before/after cases, tests/PasswordPolicyCheck.java. |
| The return service read the clock twice, allowing a midnight mismatch. | Read the date once and use it for eligibility and persistence. | report/evolution.patch and Java day-boundary checks. |
| A failed archive or restore could leave a partial destination. | Publish a validated archive exclusively; clean partial restore on failure. | Four archive checks in tests/evidence/offline-release.txt. |
| Supplier relationships could only be inferred after ordering. | Added independent supply listings and migrated past order pairs. | V3 migration check preserved stock and outstanding quantities. |
