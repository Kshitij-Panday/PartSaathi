# Stage 7 · Proposed access rules

This is a design for review. No authentication or data migration has been implemented. Keep demo identities local. For production, use individual accounts with organization membership, enforce permissions on the server and derive the actor from the session. Do not use the caller's seller or buyer ID as proof of identity.

| Actor | Allow | Deny in tests |
|---|---|---|
| Supplier | Own inventory and quotes for unlocked requests assigned to that supplier | Other suppliers’ records and operations, closed, rejected and future-wave requests |
| Buyer | Create requests and accept offers for their own organization when authorized | Other buyers’ requests, direct edits to supplier stock and unapproved substitutions |
| Technician | Inspect the assigned request and record a scoped decision with actor and time | Unassigned matches, closed requests, direct acceptance using the technician role |
| Unauthenticated visitor | Explicit local demo only | All live business operations |

Inventory search should expose a limited, masked result. Raw item and supplier listings should stay owner-only. Reveal the selected supplier only after acceptance. Test alternate URL IDs as well as changed payload IDs.

## Scope selected on 17 December

Use platform-wide technicians explicitly assigned to that request. Check active assignment on every read and write, including a second check inside the decision transaction. A platform role alone grants no request access. Deny revoked or expired assignments, record the assigner and reviewer, and never permit self-assignment.

## Legacy data

Add nullable ownership and reviewer fields after schema review. Write trusted identities on new operations. Backfill only provable mappings, keep historical actors unknown where evidence is missing, and quarantine ambiguous open matches for review. Verify row counts on a copy and rehearse rollback. Require fresh authorization before old approvals can release stock.
