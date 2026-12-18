# Stage 5 — C4 Architecture Diagrams

## A1 — Level 1: System Context

```plantuml
@startuml
!include [https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Context.puml](https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Context.puml)

title C4 Level 1 — System Context: Project Library

Person(librarian, "Librarian", "Manages books, members, loans, and reservations through the web UI.")
Person(operator, "Operator / Developer", "Queries member records from the command line via gRPC.")

System(library, "Project Library", "Manages the library catalog, members, loans, and reservations.")

Rel(librarian, library, "Uses", "HTTP")
Rel(operator, library, "Queries members via CLI")

SHOW_LEGEND()
@enduml
```

Project Library manages books, members, loans, and reservations for two roles: the Librarian (using the browser interface) and the Operator/Developer (using the command-line client). The system has no external systems. `MemberClientApp` is part of the library system because it lives in the same repository, shares the domain model and protobuf contract, and is packaged in the same application image. SQLite is also part of the library system because it is an embedded local database file managed directly by the application rather than an independent external service.

---

## A2 — Level 2: Container

```plantuml
@startuml
!include [https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Container.puml](https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Container.puml)

title C4 Level 2 — Container: Project Library

Person(librarian, "Librarian", "Uses the web browser to operate the library.")
Person(operator, "Operator / Developer", "Runs the gRPC client from the command line.")

System_Boundary(library_sys, "Project Library") {
    Container(browser_ui, "Browser UI", "HTML, CSS, JavaScript", "Single-page interface served as static classpath resources from /public by Javalin.")
    Container(cli_client, "Member CLI Client", "Java 21, gRPC Stub", "MemberClientApp. Lists all members and queries specific member IDs.")

    Container_Boundary(jvm, "Library Server JVM (App.java)") {
        Container(rest_api, "REST API Server", "Java 21, Javalin 7.2.3", "Serves static UI files and exposes REST JSON endpoints for books, members, loans, and reservations.")
        Container(grpc_server, "gRPC Server", "Java 21, gRPC Netty 1.85.1", "Exposes the Member gRPC service for reading member records.")
    }

    ContainerDb(sqlite, "Database", "SQLite", "Stores books, members, loans, and reservations in a single file.")
}

Rel(librarian, browser_ui, "Uses", "HTTPS / HTTP")
Rel(browser_ui, rest_api, "Calls API and loads static files", "HTTP and JSON, port 7070")
Rel(operator, cli_client, "Executes", "CLI args")
Rel(cli_client, grpc_server, "Queries members", "gRPC and protobuf, port 50051")
Rel(rest_api, sqlite, "Reads and writes", "JDBC / ORMLite")
Rel(grpc_server, sqlite, "Reads", "JDBC / ORMLite")

SHOW_LEGEND()
@enduml
```

Sharing one JVM and one SQLite database between the REST and gRPC servers simplifies deployment and avoids inter-process network latency (one benefit), but couples both interfaces so a crash, memory issue, or restart affects both servers simultaneously (one cost).

| C4 Container | Compose Service |
| :--- | :--- |
| Browser UI | None (runs in the user's browser; static files served by `library`) |
| REST API Server | `library` |
| gRPC Server | `library` |
| Member CLI Client | `member-client` (profile `tools`) |
| Database (SQLite) | Volume `library-data` mounted at `/data/database.db` |

---

## A3 — Level 3: Component

```plantuml
@startuml
!include [https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Component.puml](https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Component.puml)

title C4 Level 3 — Component: Library Server JVM

Container(browser_ui, "Browser UI", "HTML, CSS, JavaScript", "Sends REST requests from the browser.")
Container(cli_client, "Member CLI Client", "Java 21, gRPC Stub", "Sends gRPC requests.")
ContainerDb(sqlite, "Database", "SQLite", "Persists application data.")

Container_Boundary(server, "Library Server JVM (App.java)") {
    Component(book_ctrl, "BookController", "Javalin Handler", "Handles /books REST endpoints.")
    Component(member_ctrl, "MemberController", "Javalin Handler", "Handles /members REST endpoints.")
    Component(loan_ctrl, "LoanController", "Javalin Handler", "Handles /loans REST endpoints.")
    Component(res_ctrl, "ReservationController", "Javalin Handler", "Handles /reservations REST endpoints.")
    Component(member_grpc, "MemberGrpcService", "gRPC Adapter", "Maps gRPC member calls to MemberService.")

    Component(book_svc, "BookService", "Service", "Manages book catalog operations.")
    Component(member_svc, "MemberService", "Service", "Manages member operations.")
    Component(loan_svc, "LoanService", "Service", "Manages loan lifecycle and due dates.")
    Component(res_svc, "ReservationService", "Service", "Manages book reservations.")
    Component(loan_policy, "LoanPolicy", "Domain Policy", "Calculates loan rules and due dates.")

    Component(book_dao, "BookDao", "ORMLite DAO", "CRUD access to books table.")
    Component(member_dao, "MemberDao", "ORMLite DAO", "CRUD access to members table.")
    Component(loan_dao, "LoanDao", "ORMLite DAO", "CRUD access to loans table.")
    Component(res_dao, "ReservationDao", "ORMLite DAO", "CRUD access to reservations table.")
    Component(db, "Database", "ORMLite ConnectionSource", "Creates JDBC connection, tables, and seed data.")
}

Rel(browser_ui, book_ctrl, "Calls", "HTTP/JSON")
Rel(browser_ui, member_ctrl, "Calls", "HTTP/JSON")
Rel(browser_ui, loan_ctrl, "Calls", "HTTP/JSON")
Rel(browser_ui, res_ctrl, "Calls", "HTTP/JSON")
Rel(cli_client, member_grpc, "Calls", "gRPC/protobuf")

Rel(book_ctrl, book_svc, "Uses", "Java")
Rel(member_ctrl, member_svc, "Uses", "Java")
Rel(loan_ctrl, loan_svc, "Uses", "Java")
Rel(res_ctrl, res_svc, "Uses", "Java")
Rel(member_grpc, member_svc, "Uses", "Java")

Rel(book_svc, book_dao, "Uses", "Java")
Rel(member_svc, member_dao, "Uses", "Java")
Rel(loan_svc, loan_dao, "Uses", "Java")
Rel(loan_svc, book_svc, "Uses", "Java")
Rel(loan_svc, member_dao, "Reads members directly", "Java")
Rel(loan_svc, loan_policy, "Uses", "Java")
Rel(res_svc, res_dao, "Uses", "Java")
Rel(res_svc, member_dao, "Reads members directly", "Java")
Rel(res_svc, loan_dao, "Reads loans directly", "Java")
Rel(res_svc, book_svc, "Uses", "Java")

Rel(book_dao, db, "Uses", "ORMLite")
Rel(member_dao, db, "Uses", "ORMLite")
Rel(loan_dao, db, "Uses", "ORMLite")
Rel(res_dao, db, "Uses", "ORMLite")
Rel(db, sqlite, "Reads/Writes", "JDBC")

SHOW_LEGEND()
@enduml
```

The most coupled component is `MemberDao` (or `ReservationService` / `LoanService` depending on count): `MemberDao` has 3 incoming arrows (`MemberService`, `LoanService`, `ReservationService`) and 1 outgoing arrow (`Database`), totaling 4; `ReservationService` has 1 incoming arrow (`ReservationController`) and 4 outgoing arrows (`ReservationDao`, `MemberDao`, `LoanDao`, `BookService`), totaling 5; `LoanService` has 1 incoming arrow (`LoanController`) and 4 outgoing arrows (`LoanDao`, `BookService`, `MemberDao`, `LoanPolicy`), totaling 5. The two services that read another module's data directly are `LoanService` (uses `MemberDao`) and `ReservationService` (uses `MemberDao` and `LoanDao`).