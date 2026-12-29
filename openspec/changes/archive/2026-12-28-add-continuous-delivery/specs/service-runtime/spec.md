# Spec Delta

## ADDED Requirements

### Requirement: Migrate and exit
The image SHALL be able to apply the pending migrations and exit by itself, without listening for HTTP, when the environment asks for it. The exit status MUST be 0 only when the schema is up to date and matches what the service expects.

#### Scenario: Empty database
- **GIVEN** an empty database and the image started in this mode
- **WHEN** it finishes
- **THEN** every migration is applied, the exit status is 0 and no port was opened

#### Scenario: Nothing to apply
- **GIVEN** a database with every migration applied
- **WHEN** the image runs in this mode
- **THEN** the exit status is 0 and the migration history is unchanged

#### Scenario: Migration not possible
- **GIVEN** a database that refuses the credentials
- **WHEN** the image runs in this mode
- **THEN** it exits by itself with a non-zero status and the log names the cause
