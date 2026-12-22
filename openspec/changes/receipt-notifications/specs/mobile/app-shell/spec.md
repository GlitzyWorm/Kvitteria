# Spec Delta

## MODIFIED Requirements

### Requirement: Data is refreshed explicitly
Every list and dashboard SHALL offer pull-to-refresh and SHALL reload when its screen returns to the
foreground. The app SHALL NOT poll in the background, except for the notification check while notifications are on.

#### Scenario: Returning to the app
- **WHEN** the app returns to the foreground on the Pipeline tab
- **THEN** its data reloads

#### Scenario: Notifications off
- **WHEN** notifications are off
- **THEN** the app makes no requests while it is in the background
