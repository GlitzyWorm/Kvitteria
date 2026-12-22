# Spec Delta

## MODIFIED Requirements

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
