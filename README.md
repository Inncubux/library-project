# Project Library: The Monolith

## Introduction

Project Library is a small library management system you run in your browser. It keeps track of the books in the
collection, the members who borrow them, and the loans and reservations that connect the two.

As a user you can:

- Browse the catalog of books and add new titles.
- Register members.
- Check out a book to a member and return it when they're done.
- Reserve a book and fulfill the reservation once a copy is available.
- See which loans are overdue and what late fees apply.

Everything runs in a single web app backed by a local SQLite database, so there is nothing else to install or configure:
start it and it's ready to use.

## Using the app

The browser UI is a single page with four tabs. Each tab has a small form at the top to create records, and a table
below that lists what already exists.

| Tab              | What you can do                                                                                                                                    |
|------------------|----------------------------------------------------------------------------------------------------------------------------------------------------|
| **Books**        | Add a book (title, author, ISBN, number of copies) and see total vs. available copies.                                                             |
| **Members**      | Register a member (name, email).                                                                                                                   |
| **Loans**        | Check out a book to a member by their IDs; return a loan with its **Return** button. The table shows due date, return status, and any overdue fee. |
| **Reservations** | Reserve a book by member and book IDs; turn a reservation into a loan with **Fulfill**.                                                            |

The page is plain HTML + Bulma CSS + a single `app.js`. It calls the same REST endpoints documented below and re-renders
the tables after each action, so there is no build step for the frontend.

## Stack

- **Backend**: [Javalin](https://javalin.io) 7 (Jetty 12)
- **Database**: SQLite (via `org.xerial:sqlite-jdbc`)
- **ORM**: [ORMLite](https://ormlite.com) 6.1
- **JSON**: [Jackson](https://github.com/FasterXML/jackson-databind)
- **Frontend**: [Bulma](https://bulma.io) CSS (CDN) + vanilla JavaScript
- **Build**: Gradle (`application` plugin)

## Architecture

A classic **monolith** with a layered structure. Requests flow one-way down the stack:

```
controller ──▶ service ──▶ dao ──▶ model (persisted via ORMLite)
```

| Layer      | Package         | Responsibility                                         |
|------------|-----------------|--------------------------------------------------------|
| Controller | `...controller` | HTTP routes, JSON (de)serialization, status codes      |
| Service    | `...service`    | Business rules (checkout, returns, fees, reservations) |
| DAO        | `...dao`        | ORMLite CRUD & paginated query wrappers                                   |
| Model      | `...model`      | Domain entities & pagination DTO (`Page<T>`)                |
| Database   | `...db`         | Connection source, table creation, seed data           |

Wiring is done manually in `App.main`: DAOs → services → controllers, then each controller registers its own routes on a
shared `Javalin` instance. Static files in `src/main/resources/public` are served at `/`. A class diagram lives in
`docs/class-diagram.puml`.

## Project structure

```
src/main/java/cl/ucn/disc/arqsist/library/
├── App.java                      # entry point & manual DI wiring
├── bench/BenchmarkSeed.java      # reproducible 10k-book dataset generator
├── controller/                   # Javalin route handlers
├── service/                      # business logic & pagination validation
├── dao/                          # ORMLite DAO & OFFSET/LIMIT wrappers
├── db/Database.java              # connection, tables, seeding
└── model/                        # Book, Member, Loan, Reservation, Page<T>
src/main/resources/public/        # static frontend (index.html, app.js)
src/test/java/...                 # JUnit 5 tests (including BookPaginationTest)
docs/
├── class-diagram.puml            # PlantUML class diagram
├── benchmark-stage-4.md          # Stage 4 REST API performance report
└── bench/                        # JMeter test plan, CSV IDs, baseline & after runs
```

## Domain

- **Book** — `title`, `author`, `isbn`, `totalCopies`, `availableCopies`.
- **Member** — `name`, `email`.
- **Loan** — links a member to a book with `loanDate`, `dueDate`, `returnDate`, `returned`, `overdueFee`.
- **Reservation** — links a member to a book with `reservedAt`, `fulfilled`.
- **Page\<T\>** — generic pagination envelope with `items`, `page`, `size`, `total`, `totalPages`.

### Business rules:

- Checkout decrements `availableCopies` and sets a due date.
- Returning a loan increments `availableCopies`; overdue returns accrue a fee of 1.0 per day past due.
- A reservation can later be *fulfilled*, turning it into a loan.
- Book listing defaults to `page=1` and `size=20` (max `100`); out-of-range parameters return HTTP `400 Bad Request`.

## Run

```bash
./gradlew run
```

Then open http://localhost:7070

The SQLite database file `database.sqlite` is created in the project directory on first run and seeded with a few books
and members.

## REST API

| Method | Path                         | Description                                     |
|--------|------------------------------|-------------------------------------------------|
| GET    | `/books`                     | List books paginated (`?page=1&size=20`, max `size=100`)                    |
| POST   | `/books`                     | Add a book `{title, author, isbn, totalCopies}` |
| GET    | `/books/{id}`                | Get one book                                    |
| GET    | `/members`                   | List all members                                |
| POST   | `/members`                   | Register a member `{name, email}`               |
| GET    | `/loans`                     | List all loans                                  |
| POST   | `/loans`                     | Checkout `?memberId=&bookId=`                   |
| POST   | `/loans/{id}/return`         | Return a loan                                   |
| GET    | `/loans/overdue`             | List overdue loans                              |
| GET    | `/reservations`              | List all reservations                           |
| POST   | `/reservations`              | Reserve `?memberId=&bookId=`                    |
| POST   | `/reservations/{id}/fulfill` | Fulfill a reservation                           |

### gRPC API

The member module is also a gRPC service. The contract is `src/main/proto/member.proto`. The server binds to `127.0.0.1:50051` at startup. The browser keeps using REST. `MemberClientApp` is an example gRPC client.

| RPC | Request | Reply |
| --- | --- | --- |
| `RegisterMember` | `RegisterMemberRequest` | `MemberMessage` |
| `ListMembers` | `ListMembersRequest` | `ListMembersReply` |
| `GetMember` | `GetMemberRequest` | `MemberMessage` |

A missing member gives the gRPC status `NOT_FOUND`. There is no TLS and no authentication: the server accepts connections from the local host only.

Start the app with `./gradlew run`. Then run the client in a second terminal:

```bash
./gradlew runClient
./gradlew runClient --args="1 2"
```

## Docker

Docker runs the library server and the gRPC client without a local JDK or Gradle installation.

### Run the system

1. Build and start the server:

```bash
docker compose up -d --build
```

2. View the server logs:

```bash
docker compose logs -f library
```

3. Stop the server:

```bash
docker compose down
```

### Run the gRPC client

The `member-client` service uses the `tools` profile. It does not start with `docker compose up`. Run it with:

```bash
docker compose run --rm member-client
```

Pass member IDs as arguments to query specific members:

```bash
docker compose run --rm member-client 1 2
```

### Data persistence

The SQLite database is stored in the named volume `library-data`, mounted at `/data/database.db`. The data persists after `docker compose down`.

To delete the volume and reset the database to seed data:

```bash
docker compose down -v
```

### Environment variables

| Variable | Read by | Default | Meaning |
| :--- | :--- | :--- | :--- |
| `DB_PATH` | `App` | `database.db` | Path of the SQLite file. |
| `GRPC_BIND_HOST` | `App` | `127.0.0.1` | Address that the gRPC server binds to. |
| `GRPC_TARGET_HOST` | `MemberClientApp` | `127.0.0.1` | Host name of the gRPC server to call. |

In Docker, the image sets `DB_PATH=/data/database.db` and `GRPC_BIND_HOST=0.0.0.0`. Compose sets `GRPC_TARGET_HOST=library` for `member-client`.

### Image size

The image `library:stage5` has a content size of **157 MB** and a disk usage of **543 MB** in Docker Desktop (`docker image ls library:stage5`).

### Security limits

The system has no TLS and no authentication. Compose binds the gRPC port (`50051`) to the host loopback interface (`127.0.0.1:50051:50051`). Do not expose this port to untrusted networks.
### Notes & examples

All responses are JSON. `POST` bodies are JSON; loan/reservation creation passes the IDs as query parameters instead of
a body.

Add a book:

```bash
curl -X POST http://localhost:7070/books \
  -H "Content-Type: application/json" \
  -d '{"title":"Clean Architecture","author":"Robert C. Martin","isbn":"9780134494166","totalCopies":2}'
```

Check out book `1` to member `1`:

```bash
curl -X POST "http://localhost:7070/loans?memberId=1&bookId=1"
```

Return loan `1`:

```bash
curl -X POST http://localhost:7070/loans/1/return
```

List overdue loans:

```bash
curl http://localhost:7070/loans/overdue
```

Reserve and then fulfill a reservation:

```bash
curl -X POST "http://localhost:7070/reservations?memberId=1&bookId=1"
curl -X POST http://localhost:7070/reservations/1/fulfill
```

## Build & tests

```bash
./gradlew build
```

---
&copy; 2026 Diego Urrutia-Astorga, Arquitectura de Software, Universidad Católica del Norte.
