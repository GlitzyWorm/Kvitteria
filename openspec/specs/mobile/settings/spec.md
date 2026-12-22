# mobile/settings Specification

## Purpose

Gives members their account and language, and lets those with permission run the household: its members,
what they may do, its mailboxes and its pipeline.

## Requirements

### Requirement: Settings has five sections
Settings SHALL offer Konto, Husstand, Rettigheder, Postkasser and Pipeline, and SHALL reload the shown section
when opened and on a section change.

#### Scenario: Opening settings
- **WHEN** a member opens Settings
- **THEN** Konto is shown and every section is reachable

### Requirement: Konto shows the account
Konto SHALL show the member's initials, name, email, role and permissions, the language choice, the notifications
switch, the server address with a change action, the app and server versions, the server's update state, a link to
licences, and sign out.

#### Scenario: Signing out
- **WHEN** a member signs out
- **THEN** the session is cleared and the app returns to the gate

#### Scenario: Update state unavailable
- **WHEN** the update status can't be loaded
- **THEN** Konto shows everything else, and no update row

#### Scenario: Turning notifications on
- **WHEN** a member turns the notifications switch on and Android allows it
- **THEN** the switch shows on and background checks begin

#### Scenario: Notifications blocked
- **WHEN** Android does not allow the app to post notifications
- **THEN** the switch shows off with the reason and a way to the system setting

### Requirement: Husstand manages members
Husstand SHALL list every member with initials, name, email, role, status and last seen, marking the current
member. With `ManageUsers` it SHALL offer invite and manage.

#### Scenario: Inviting
- **WHEN** a member with `ManageUsers` invites an address
- **THEN** the member is pre-authorized, and the app explains that no email is sent

#### Scenario: Duplicate address
- **WHEN** the server answers 409
- **THEN** its message is shown in the dialog

#### Scenario: Managing a member
- **WHEN** an admin changes a member's name, role or status
- **THEN** the change is saved and the list refreshes

#### Scenario: Last admin
- **WHEN** a change would remove the last active admin
- **THEN** the server's message is shown in the dialog

#### Scenario: No permission
- **WHEN** a member lacks `ManageUsers`
- **THEN** the list is read-only

### Requirement: Rettigheder sets what members may do
Rettigheder SHALL list every permission with its label and description, showing which members hold. With
`ManageSettings` a change SHALL save at once and roll back on failure. Without it the list SHALL be read-only
with the reason.

#### Scenario: Toggling a permission
- **WHEN** a member with `ManageSettings` turns a permission on
- **THEN** the full set is saved

#### Scenario: Save fails
- **WHEN** the save fails
- **THEN** the toggle returns and the failure is shown

### Requirement: Postkasser manages mailboxes
Postkasser SHALL list the current member's mailboxes first and other members' after, each showing its last
error. With `ManageMailboxes` it SHALL offer add, edit, enable, and remove with confirmation.

#### Scenario: Several mailboxes of mine
- **WHEN** a member owns two mailboxes
- **THEN** both appear under their own mailboxes

#### Scenario: Validation
- **WHEN** a required field is missing or the port isn't between 1 and 65535
- **THEN** the field shows a localized error and nothing is sent

#### Scenario: Verification fails
- **WHEN** a save answers 502
- **THEN** the server's message is shown and the form stays open with its values

#### Scenario: Password on edit
- **WHEN** a member edits a mailbox and leaves the password empty
- **THEN** the stored password is kept

#### Scenario: Owner
- **WHEN** a member adds a mailbox
- **THEN** they can choose the owner from the household's members

### Requirement: Pipeline settings can be edited
The Pipeline section SHALL show every pipeline setting with the model chosen from Ollama's list. With
`ManageSettings` it SHALL validate locally with the server's ranges, and offer save and discard only while
something changed. Without it the form SHALL be read-only with the reason.

#### Scenario: Out of range
- **WHEN** a value is outside its range
- **THEN** the field shows the range and save is disabled

#### Scenario: Model unavailable
- **WHEN** the model list can't be loaded
- **THEN** the current model is still shown and the other settings can be saved

#### Scenario: Discarding
- **WHEN** a member discards changes
- **THEN** the fields return to the saved values

### Requirement: Konto announces an available update
When a newer server version is available, Konto SHALL show that version with a link to its release notes to every
member. Starting it SHALL be offered according to the member's permission and whether the server can start updates.

#### Scenario: Can start it
- **WHEN** a member with `ManageSettings` views an available update and the server can start one
- **THEN** an update action is offered

#### Scenario: No agent
- **WHEN** a member with `ManageSettings` views an available update and the server can't start one
- **THEN** the console command is shown with a copy action, and no update action

#### Scenario: No permission
- **WHEN** a member without `ManageSettings` views an available update
- **THEN** the version is shown with the reason it can't be started, and no action

### Requirement: Starting an update is confirmed
The update action SHALL ask for confirmation, saying the server goes offline for a few minutes and a backup is taken
first. A refusal SHALL show the server's message.

#### Scenario: Refused
- **WHEN** the server answers 409 or 503
- **THEN** its message is shown and nothing else changes

### Requirement: Konto follows a started update
After confirming, Konto SHALL show progress and SHALL recheck `/update-status` and `/version` by itself until the update
reaches an outcome, because the old server keeps answering while the image downloads.

#### Scenario: Succeeds
- **WHEN** `/version` reports the target version
- **THEN** Konto says the update finished and shows the new server version

#### Scenario: Rolls back
- **WHEN** the state becomes `rolled-back` or `failed`
- **THEN** progress ends and Konto shows the outcome

#### Scenario: Needs a restore
- **WHEN** the state becomes `restore-required`
- **THEN** the app returns to the gate, which explains it

#### Scenario: Agent never starts
- **WHEN** the state hasn't reached `running` after a minute
- **THEN** progress ends and Konto says the update didn't start

### Requirement: Konto reports the last update's outcome
Konto SHALL show when the last update rolled back, with the reason.

#### Scenario: Rolled back
- **WHEN** the last state is `rolled-back`
- **THEN** Konto says the server stayed on its version, with the reason
