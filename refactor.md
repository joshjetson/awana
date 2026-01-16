# Awana UniversalController Refactor

Refactoring the `UniversalController` to match the declarative pattern from `obt_portal`.

## Goal

Transform from the current `viewRenderMap` closure-based approach to the declarative `data[key]=instruction` pattern where:
- Frontend declares what data it needs via URL params
- Backend resolves instructions and returns data
- No business logic in the controller

## Reference

See `/Users/josh/dev/obt_portal/design.md` for the target architecture.

---

## Phase 0: Foundation

**Status:** COMPLETE (2025-01-15)

Add the core declarative infrastructure to `UniversalController`:

1. [x] Add `GrailsApplication` and `SpringSecurityService` injections
2. [x] Add `buildModelFromRequest()` method
3. [x] Add `getInstructionHandlers()` method
4. [x] Add `resolveInstruction()` method
5. [x] Add `extractModelKey()` and `resolveDomain()` helpers
6. [x] Add `invokeServiceMethod()` for service instructions
7. [x] Add new declarative `showView()` action
8. [x] Add logging for debugging (println statements)
9. [x] Test that existing functionality still works
10. [x] Test that new `showView()` action works with data instructions

**Verified:** Model built correctly with `[clubs, clubCount]` keys from `data[clubs]=list:Club&data[clubCount]=count:Club`

---

## viewRenderMap Keys to Refactor

Each phase removes one key from `viewRenderMap` and updates the frontend to use declarative instructions.

### Phase 1: `clubs`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `clubs.gsp` - Changed hx-get to use `/universal/showView` with hx-vals
- `_clubs.gsp` - Updated comment
- `_clubBooks.gsp` - Updated back button
- `_clubEdit.gsp` - Updated back button and cancel button
- `_clubStudents.gsp` - Updated back button
- `_clubCreateForm.gsp` - Updated form to use declarative pattern
- `UniversalController.groovy` - Updated save() to support declarative pattern, removed 'clubs' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "clubs/clubs", "data[clubs]": "list:Club", "data[clubCount]": "count:Club"}'
```

---

### Phase 2: `students`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `students.gsp` - Changed hx-get to use `/universal/showView` with hx-vals
- `_students.gsp` - Updated comment and back button
- `_clubOverview.gsp` - Updated back button
- `_studentSearch.gsp` - Updated back button
- `_manageHouseholds.gsp` - Updated back button
- `_createHousehold.gsp` - Updated back button and cancel button
- `UniversalController.groovy` - Removed 'students' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "students/students", "data[clubs]": "list:Club", "data[studentCount]": "count:Student"}'
```

---

### Phase 3: `checkin`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `checkin.gsp` - Changed hx-get to use `/universal/showView` with hx-vals
- `_checkin.gsp` - Updated comment
- `UniversalController.groovy` - Updated comment, removed 'checkin' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "checkin/checkin", "data[households]": "list:Household"}'
```

---

### Phase 4: `clubCreateForm`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `_clubs.gsp` - Updated 2 buttons (Add Club, Create First Club)
- `UniversalController.groovy` - Removed 'clubCreateForm' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "clubs/clubCreateForm"}'
```

---

### Phase 5: `createHousehold`
**Status:** COMPLETE (2025-01-15)
**Complexity:** Simple

**Files Updated:**
- `students.gsp` - Updated Create Household button
- `UniversalController.groovy` - Removed 'createHousehold' closure

**Pattern:**
```html
hx-get="/universal/showView"
hx-vals='{"template": "students/createHousehold"}'
```

---

### Phase 6: `clubEdit`
**Status:** NOT STARTED
**Complexity:** Simple
**Current Logic:**
```groovy
'clubEdit': { params ->
    Long clubId = params.long('clubId')
    def club = universalDataService.getById(Club, clubId)
    return [
        template: 'clubs/clubEdit',
        model: [club: club]
    ]
}
```
**Target:** `showView?template=/clubs/clubEdit&data[club]=get:Club:clubId&clubId=X`

---

### Phase 7: `clubStudents`
**Status:** NOT STARTED
**Complexity:** Medium (has refresh logic)
**Current Logic:**
```groovy
'clubStudents': { params ->
    Long clubId = params.long('refreshClubId') ?: params.long('clubId')
    def club = universalDataService.getById(Club, clubId)
    if (club) {
        club.refresh()
    }
    def allStudents = universalDataService.list(Student)
    return [
        template: 'clubs/clubStudents',
        model: [club: club, allStudents: allStudents]
    ]
}
```
**Notes:** Need service method for refresh logic or handle in GSP

---

### Phase 8: `clubBooks`
**Status:** NOT STARTED
**Complexity:** Medium (has refresh logic)
**Current Logic:** Similar to clubStudents with refresh

---

### Phase 9: `createBook`
**Status:** NOT STARTED
**Complexity:** Simple
**Current Logic:**
```groovy
'createBook': { params ->
    Long clubId = params.long('clubId')
    def club = clubId ? universalDataService.getById(Club, clubId) : null
    return [
        template: 'books/createBook',
        model: [club: club]
    ]
}
```
**Target:** `showView?template=/books/createBook&data[club]=get:Club:clubId&clubId=X`

---

### Phase 10: `editBook`
**Status:** NOT STARTED
**Complexity:** Simple

---

### Phase 11: `manageHouseholds`
**Status:** NOT STARTED
**Complexity:** Simple

---

### Phase 12: `editHousehold`
**Status:** NOT STARTED
**Complexity:** Medium (has refresh logic)

---

### Phase 13: `addStudentToHousehold`
**Status:** NOT STARTED
**Complexity:** Medium (has refresh logic)

---

### Phase 14: `editStudent`
**Status:** NOT STARTED
**Complexity:** Simple

---

### Phase 15: `calendarSetup`
**Status:** NOT STARTED
**Complexity:** Medium (needs service method for "most recent calendar")

---

### Phase 16: `search`
**Status:** NOT STARTED
**Complexity:** Medium (has search logic)

---

### Phase 17: `todaysRoster`
**Status:** NOT STARTED
**Complexity:** Medium (needs service method for today's attendance query)

---

### Phase 18: `checkInFamily`
**Status:** NOT STARTED
**Complexity:** High (QR code lookup, attendance map building)
**Notes:** Needs service method

---

### Phase 19: `studentSearch`
**Status:** NOT STARTED
**Complexity:** High (multiple filter modes)
**Notes:** Needs service method

---

### Phase 20: `verseCompletion`
**Status:** NOT STARTED
**Complexity:** Medium

---

### Phase 21: `studentProgress`
**Status:** NOT STARTED
**Complexity:** Medium (calculated properties)

---

### Phase 22: `storeTransaction`
**Status:** NOT STARTED
**Complexity:** Medium (mock data - may change)

---

### Phase 23: `clubOverview`
**Status:** NOT STARTED
**Complexity:** Medium

---

### Phase 24: `attendanceRecord`
**Status:** NOT STARTED
**Complexity:** Medium (date parsing, queries)

---

### Phase 25: `attendance`
**Status:** NOT STARTED
**Complexity:** HIGH (~200 lines of business logic)
**Notes:** Large service method needed for attendance metrics

---

### Phase 26: `calendarEvents`
**Status:** NOT STARTED
**Complexity:** HIGH (returns JSON, complex date/attendance calculations)
**Notes:** May need dedicated endpoint or service method

---

### Phase 27: `sections`
**Status:** NOT STARTED
**Complexity:** Medium

---

### Phase 28: `chapterSections`
**Status:** NOT STARTED
**Complexity:** Medium

---

### Phase 29: `attendanceManagement`
**Status:** NOT STARTED
**Complexity:** Simple

---

### Phase 30: `attendanceClubOverview`
**Status:** NOT STARTED
**Complexity:** Medium (attendance stats calculation)

---

### Phase 31: `attendanceStudentSearch`
**Status:** NOT STARTED
**Complexity:** Medium

---

### Phase 32: `attendanceClubStudents`
**Status:** NOT STARTED
**Complexity:** Medium

---

### Phase 33: `checkinStudent`
**Status:** NOT STARTED
**Complexity:** Medium (date parsing, attendance lookup)

---

### Phase 34: `sidebarClubStudents`
**Status:** NOT STARTED
**Complexity:** Simple

---

### Phase 35: `updateSidebarStats`
**Status:** NOT STARTED
**Complexity:** HIGH (returns JSON, complex calculations)
**Notes:** May need dedicated endpoint or service method

---

## Completion Checklist

- [ ] Phase 0: Foundation complete
- [ ] Phases 1-6: Simple keys removed (no business logic)
- [ ] Phases 7-17: Medium complexity keys removed
- [ ] Phases 18-35: High complexity keys removed
- [ ] `viewRenderMap` completely removed
- [ ] `renderView()` action removed
- [ ] All frontend updated to use declarative pattern
- [ ] Final testing complete

---

## Notes

- SSE functionality (broadcastStudentCheckin) should remain in controller
- Some complex views may need service methods added to `UniversalDataService`
- JSON-returning endpoints (calendarEvents, updateSidebarStats) may need special handling
- Always test after each phase before moving to the next
