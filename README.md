# db-updater

CLI-Werkzeug zum Ausführen von Liquibase-Datenbankmigrationen auf Basis von Spring Boot 4.

## Verwendung

```bash
# Datenbankupdate ausführen
java -jar db-updater.jar -u
java -jar db-updater.jar --update-database

# Hilfe anzeigen
java -jar db-updater.jar --help

# Version anzeigen
java -jar db-updater.jar --version
```

## Konfiguration

Die Datenbankverbindung und Liquibase-Parameter werden über Umgebungsvariablen konfiguriert:

| Variable                   | Beschreibung                            | Standard                            |
|----------------------------|-----------------------------------------|-------------------------------------|
| `SPRING_DATASOURCE_URL`    | JDBC-URL der Datenbank                  | `jdbc:postgresql://localhost:5432/db` |
| `SPRING_DATASOURCE_USERNAME` | Datenbankbenutzer                     | *(leer)*                            |
| `SPRING_DATASOURCE_PASSWORD` | Datenbankpasswort                     | *(leer)*                            |
| `LIQUIBASE_DEFAULT_SCHEMA` | Standard-Schema für Liquibase           | `public`                            |
| `LIQUIBASE_CONTEXTS`       | Liquibase-Kontexte (kommagetrennt)      | *(alle)*                            |
| `LIQUIBASE_LABELS`         | Liquibase-Label-Filter                  | *(alle)*                            |

Alternativ kann eine `application.yaml` im Arbeitsverzeichnis oder unter `config/application.yaml`
abgelegt werden, um Spring-Boot-Konfiguration zu überschreiben.

### Schema anlegen

Liquibase legt ein fehlendes Schema nicht selbst an. Der db-updater führt deshalb vor dem Update für
`LIQUIBASE_DEFAULT_SCHEMA` (und `spring.liquibase.liquibase-schema`, falls gesetzt) ein
`CREATE SCHEMA IF NOT EXISTS <schema>` aus. Ein neu angelegtes Schema steht als `Schema <schema> angelegt.` auf
INFO im Log. Der Datenbankbenutzer braucht dafür das Recht `CREATE` auf der Datenbank; bei CloudNativePG hat es der
Eigentümer der Datenbank.

### Prüfung der Eingaben

Bevor eine Anweisung die Datenbank erreicht, prüft der db-updater jede Liquibase-Einstellung, die in SQL landet,
gegen eine Positivliste. Ein unzulässiger Wert bricht den Start ab; die Meldung nennt die Einstellung und das
erlaubte Muster, aber nicht den Wert.

| Einstellung                                                                                                   | Erlaubt                                 |
|---------------------------------------------------------------------------------------------------------------|-----------------------------------------|
| `default-schema`, `liquibase-schema`, `liquibase-tablespace`, `database-change-log-table`, `database-change-log-lock-table` | einfacher SQL-Bezeichner, höchstens 63 Zeichen |
| `contexts`, `label-filter`                                                                                    | Buchstaben, Ziffern, `_ . - , ( ) !`, Leerzeichen |
| `tag`                                                                                                         | Buchstaben, Ziffern, `_ . -`            |
| `change-log`                                                                                                  | Pfad aus Buchstaben, Ziffern, `_ . / -`, optional mit `classpath:` oder `file:` |

Datenbank-URL, Benutzer und Passwort gehen nur als Parameter an den JDBC-Treiber und nie in eine SQL-Anweisung;
sie werden nicht geprüft, damit ein Passwort jedes Zeichen enthalten darf.

## Changelogs

Die Liquibase-Changelogs werden unter `src/main/resources/db/changelog/` abgelegt.
Die Masterdatei `db.changelog-master.yaml` bindet alle Teilmigrationen ein:

```yaml
databaseChangeLog:
  - include:
      file: db/changelog/v1/001-init.yaml
  - include:
      file: db/changelog/v1/002-weitere-migration.yaml
```

## Build

```bash
mvn clean package
```

Das fertige Jar liegt unter `target/app.jar`. `mvn verify` prüft zusätzlich Checkstyle und die Testabdeckung
(100 % Zeilen, Zweige und Methoden), wie in Paladins-Inn/torg.

## Releases

Versionen und `CHANGELOG.md` erzeugt [release-please](https://github.com/googleapis/release-please) aus den
Conventional Commits auf `main` (`.github/workflows/release-please.yml`), wie in Paladins-Inn/torg:

1. Jeder Push auf `main` baut das Image `quay.io/paladinsinn/db-updater:<version>-SNAPSHOT` und `latest`.
2. release-please hält einen Release-Pull-Request offen. Sein Merge setzt die Version in `pom.xml`, schreibt
   `CHANGELOG.md`, legt Tag `v<version>` und GitHub-Release an und baut das Release-Image
   `quay.io/paladinsinn/db-updater:<version>`.
3. Danach setzt ein Pull Request von release-please die nächste `-SNAPSHOT`-Version; der Workflow merged ihn sofort.

Versionen werden nie von Hand geändert.

## Beispiel: Kubernetes Job

```yaml
apiVersion: batch/v1
kind: Job
metadata:
  name: db-updater
spec:
  template:
    spec:
      containers:
        - name: db-updater
          image: registry.example.com/db-updater:latest
          args: ["--update-database"]
          env:
            - name: SPRING_DATASOURCE_URL
              value: "jdbc:postgresql://postgres:5432/mydb"
            - name: SPRING_DATASOURCE_USERNAME
              valueFrom:
                secretKeyRef:
                  name: db-secret
                  key: username
            - name: SPRING_DATASOURCE_PASSWORD
              valueFrom:
                secretKeyRef:
                  name: db-secret
                  key: password
      restartPolicy: Never
```

## Lizenz

GNU Affero General Public License v3.0 – siehe [LICENSE](LICENSE).

