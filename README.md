# MoneyFollows

A small core banking system. Customers hold rupee accounts and move money between them, and the balance stays right even when requests are retried, repeated or run at the same time.

Java 25, Spring Boot 4.2 and PostgreSQL 18. The dashboard is in [MoneyFollowsUI](https://github.com/V4run-Sharma/MoneyFollowsUI).

## Run it

You need Docker, and both repos side by side:

```bash
git clone https://github.com/V4run-Sharma/MoneyFollows.git
git clone https://github.com/V4run-Sharma/MoneyFollowsUI.git
cd MoneyFollows
docker compose up --build
```

Open http://localhost:8088 once the `demo` container says that the demo data was added.

| Log in as | Password | Role |
| --- | --- | --- |
| `asha@example.com` | `demo-password-123` | Customer |
| `ravi@example.com` | `demo-password-123` | Customer |
| `admin@example.com` | `demo-admin-password` | Admin, who acts as the bank teller |

These passwords are public, so the port is open to your own computer only. `docker compose down --volumes` removes everything, including the data.

To see a safe retry, send the same transfer twice with one `Idempotency-Key`. The second answer is the same, with the header `Idempotency-Replayed: true`, and the money moves once.

## Architecture

```mermaid
flowchart LR
  user(["Customer or admin"]) --> web["Dashboard<br/>React, served by nginx"]
  web -->|"/api/v1"| app
  subgraph app["MoneyFollows, one Spring Boot application"]
    direction TB
    identity["identity<br/>users, login, passkeys"]
    transactions["transactions<br/>transfers, cash, history"]
    customers["customers"]
    accounts["accounts<br/>status, balance"]
    transactions --> accounts
    transactions --> identity
    identity --> customers
  end
  app --> db[("PostgreSQL")]
```

A transfer runs in one database transaction:

1. Check the password, before the transaction starts, because hashing is slow.
2. Claim the `Idempotency-Key`. If it was used before, return the original result.
3. Lock both accounts, always in id order.
4. Check status and funds, then write both balances, the transaction and its two entries.
5. Commit. If any step fails, everything rolls back, including the key.

## Why it is built this way

| Choice | Reason | What it costs |
| --- | --- | --- |
| One application with strict modules | A transfer fits in one local transaction. A test enforces the boundaries | Modules cannot be deployed or scaled separately |
| Row locks, not optimistic locking | One busy account behaves predictably, without retry loops | Transfers on the same account run one at a time |
| Locks in id order | Opposite transfers at the same moment cannot deadlock | None |
| A stored balance plus entries | Reads are fast, and the entries prove the balance | Two places must agree, so a test compares them |
| Idempotency keys in the same database | The key and the money commit together | Old keys need cleaning up one day |
| `NUMERIC` in the database, strings in JSON | Floating point numbers lose paise | Clients must not calculate with them carelessly |
| Session cookie, not a token in the browser | JavaScript cannot read it, and it is easy to revoke | The server keeps state, so a restart logs everyone out |
| The password again for each transfer | A stolen session cannot move money | One more field to fill in |

The design documents go further: [HLD](docs/stage-1/HLD.md), [LLD](docs/stage-1/LLD.md), [ERD](docs/stage-1/ERD.md) and [UML](docs/stage-1/UML.md). The HLD also lists the [known gaps](docs/stage-1/HLD.md#9-known-gaps). Close the first two before any public deployment.

## Develop

You need JDK 25, Docker for the tests, and PostgreSQL 18 with an empty database called `moneyfollows`.

1. Create `application-local.properties` in this folder. Git ignores it.

   ```properties
   spring.datasource.username=your-postgres-user
   spring.datasource.password=your-postgres-password
   # Creates an admin at startup. The password needs at least 12 characters
   moneyfollows.admin.email=admin@example.com
   moneyfollows.admin.password=choose-one-yourself
   ```

2. Start the backend with `./mvnw spring-boot:run`. Flyway creates the tables.
3. Start the dashboard as its README describes.

`./mvnw verify` runs every test. The `*IT` classes start their own Postgres 18 in Docker, because other databases lock differently. The concurrency tests run 20 times each.
