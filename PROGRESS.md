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
- [ ] ExtractClient.kt
- [ ] InboxWorker.kt
- [ ] Transaction handling
- [ ] Worker start triggers
- [ ] Settings UI

### CHECKPOINT A
- [ ] Provide install command and phone tests

## Step 3: Alarms
- [ ] AlarmScheduler
- [ ] AlarmReceiver
- [ ] Notifier
- [ ] BootReceiver
- [ ] Manifest entries

### CHECKPOINT B
- [ ] Phone tests and adb alarm list command

## Step 4: Bridge and UI
- [ ] Missing bridge methods
- [ ] All screens
- [ ] Flutter analyze

### CHECKPOINT C
- [ ] Click-by-click test

## Step 5: Release
- [ ] Run tests
- [ ] Build release APK
- [ ] Search for secrets
- [ ] Update README
- [ ] List acceptance tests
