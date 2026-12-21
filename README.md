# IEUFind – Smart Campus Lost and Found System

IEUFind is a Java Swing desktop application for Izmir University of Economics students. Students report lost or found items, the server compares the reports with a weighted similarity score, and both sides get a notification when a match is found.

SE 360 course project by **Murat Erdoğan** and **Batuhan Bulut**.

## Features

- Register and log in (passwords are stored as SHA-256 hashes)
- Report a lost or found item (name, category, color, brand, location, date, description)
- Automatic matching on the server with a weighted similarity score (threshold 50%)
- Notifications for both users when a match is created, accepted, rejected or returned
- Security question: the finder writes a question about the item, and only the owner who answers it correctly can accept the match (3 wrong answers reject it)
- Users never see other people's reports, only their own matches

## Technologies

- Java 21, Maven
- Swing (GUI)
- SQLite with JDBC (`sqlite-jdbc`)
- Java Sockets: client-server on port 5050, one thread per client
- JUnit 4

## Project structure

```
src/main/java/com/ieufind/
  ErdoganBulut.java                  main class: starts the server and the client window
  Server.java                        socket server with an inner ClientHandler thread
  MainFrame.java                     Swing client window
  Message.java                       serializable request/response sent over the socket
  DatabaseManager.java               all SQL, matching, accept/reject/return logic
  User.java
  Report.java                        abstract class (Type and Status enums)
  LostReport.java                    extends Report
  FoundReport.java                   extends Report, also checks the security question
  Match.java                         match with Status enum
  MatchScoreComparator.java          sorts matches by score (highest first)
  SimilarityStrategy.java            interface
  WeightedSimilarityCalculator.java  implements SimilarityStrategy
src/test/java/com/ieufind/
  IEUFindTest.java                   10 JUnit 4 tests
```

## How to run

1. Open the project in IntelliJ IDEA with JDK 21 (Maven downloads the libraries).
2. Run `com.ieufind.ErdoganBulut`. The first window also starts the server; more windows connect to the same server.
3. To run only the server: run `ErdoganBulut` with the argument `server`.

The database file `data/ieufind.db` is created automatically.

## Tests

```
mvn test
```
