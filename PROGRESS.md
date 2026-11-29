# Deadline Dost Progress

## Step 0: Start
- [x] Run git status - clean state
- [x] No phase2-fixes.patch found

## Step 1: Reducer
- [x] Delete TaskReducerTest.kt
- [x] Change TaskChange.Update to Update(taskId, newDueAt, confirmed)
- [x] Implement reduce() following section 9 table
- [x] Re-read reduce() against table and verify each row
- [x] Commit Step 1

## Step 2: Network and Worker
- [x] ExtractClient.kt
- [x] InboxWorker.kt
- [x] Transaction handling
- [x] Worker start triggers
- [x] Settings UI

### CHECKPOINT A
- [x] Provide install command and phone tests (device results not recorded)

## Step 3: Alarms
- [x] AlarmScheduler
- [x] AlarmReceiver
- [x] Notifier
- [x] BootReceiver
- [x] Manifest entries

### CHECKPOINT B
- [x] Provide phone tests and adb alarm list command (device tests pending)

## Step 4: Bridge and UI
- [x] Missing bridge methods
- [x] All screens
- [x] Flutter analyze
- [x] Debug APK build

### CHECKPOINT C
- [x] Provide click-by-click test
- [ ] Device UI acceptance

## Step 5: Release
- [ ] Run tests
- [ ] Build release APK
- [ ] Search for secrets
- [ ] Update README
- [ ] List acceptance tests
